// One page of the helper: a window of its own with a web view in it, and the hooks that tell the app when a page loaded, answer a page with markup the app gave, and run a script before the page's own.
use crate::send;
use serde_json::json;
use std::cell::RefCell;
use std::rc::Rc;
use tao::dpi::LogicalSize;
use tao::event_loop::EventLoopWindowTarget;
use tao::platform::windows::WindowBuilderExtWindows;
use tao::window::{Window, WindowBuilder};
use webview2_com::Microsoft::Web::WebView2::Win32::*;
use webview2_com::*;
use windows::core::{Interface, BOOL, HSTRING, PWSTR};
use windows::Win32::UI::Shell::SHCreateMemStream;
use wry::{MemoryUsageLevel, WebContext, WebView, WebViewBuilder, WebViewBuilderExtWindows, WebViewExtWindows};

pub struct Page {
    pub window: Window,
    pub webview: WebView,
    // The command to answer when the page that is loading finishes.
    loading: Rc<RefCell<Option<u64>>>,
    // Markup to answer the next request for this address with, so it runs there with the cookies of the site.
    markup: Rc<RefCell<Option<(String, String)>>>,
    // The script that runs before the page's own, kept so a new one takes its place.
    first: Rc<RefCell<Option<String>>>,
    // True for the window a person sees.
    pub shown: bool,
}

impl Page {
    // Every page takes the same switches, since the engine of the profile starts with those of its first page.
    pub fn open<T>(target: &EventLoopWindowTarget<T>, context: &mut WebContext, url: Option<&str>, switches: &str) -> std::result::Result<Page, String> {
        let shown = url.is_some();
        let host = url.map(|u| u.split("://").nth(1).unwrap_or(u).split('/').next().unwrap_or(u).to_string());
        let window = WindowBuilder::new()
            .with_title(host.unwrap_or_else(|| "Sumizuri".into()))
            .with_inner_size(LogicalSize::new(if shown { 1000.0 } else { 1280.0 }, if shown { 760.0 } else { 800.0 }))
            .with_visible(shown)
            .with_skip_taskbar(!shown)
            .build(target)
            .map_err(|e| e.to_string())?;
        let mut builder = WebViewBuilder::new_with_web_context(context).with_additional_browser_args(switches).with_ipc_handler(move |request| {
            // A script run by the app answers here, as an object with the number of its command and its value.
            if let Ok(answer) = serde_json::from_str::<serde_json::Value>(request.body()) {
                if let Some(number) = answer.get("i").and_then(|v| v.as_u64()) {
                    send(json!({ "id": number, "value": answer.get("v").cloned().unwrap_or(serde_json::Value::Null) }));
                }
            }
        });
        builder = match url {
            Some(address) => builder.with_url(address),
            None => builder.with_url("about:blank"),
        };
        let webview = builder.build(&window).map_err(|e| e.to_string())?;
        if !shown {
            // A page nobody sees gives back the memory it can.
            let _ = webview.set_memory_usage_level(MemoryUsageLevel::Low);
        }
        let page = Page {
            window,
            webview,
            loading: Rc::new(RefCell::new(None)),
            markup: Rc::new(RefCell::new(None)),
            first: Rc::new(RefCell::new(None)),
            shown,
        };
        page.hook().map_err(|e| e.to_string())?;
        Ok(page)
    }

    fn hook(&self) -> windows::core::Result<()> {
        let core = self.webview.webview();
        let environment = self.webview.environment();
        let loading = self.loading.clone();
        let mut token = 0;
        unsafe {
            guard(&core)?;
            core.add_NavigationCompleted(
                &NavigationCompletedEventHandler::create(Box::new(move |sender, args| {
                    let Some(args) = args else { return Ok(()) };
                    if loading.borrow().is_none() {
                        return Ok(());
                    }
                    let mut ok = BOOL::default();
                    args.IsSuccess(&mut ok)?;
                    let mut web = COREWEBVIEW2_WEB_ERROR_STATUS::default();
                    args.WebErrorStatus(&mut web)?;
                    let mut status = 0;
                    if let Ok(second) = args.cast::<ICoreWebView2NavigationCompletedEventArgs2>() {
                        let _ = second.HttpStatusCode(&mut status);
                    }
                    // A navigation that another one replaced, such as a redirect, is not the end of the load.
                    if !ok.as_bool() && status == 0 && web == COREWEBVIEW2_WEB_ERROR_STATUS_OPERATION_CANCELED {
                        return Ok(());
                    }
                    let Some(id) = loading.borrow_mut().take() else { return Ok(()) };
                    let mut address = PWSTR::null();
                    let url = match sender {
                        Some(view) if view.Source(&mut address).is_ok() => take_pwstr(address),
                        _ => String::new(),
                    };
                    send(json!({ "id": id, "ok": ok.as_bool(), "status": status, "web": web.0, "url": url }));
                    Ok(())
                })),
                &mut token,
            )?;
            core.AddWebResourceRequestedFilter(&HSTRING::from("*"), COREWEBVIEW2_WEB_RESOURCE_CONTEXT_DOCUMENT)?;
            let markup = self.markup.clone();
            core.add_WebResourceRequested(
                &WebResourceRequestedEventHandler::create(Box::new(move |_, args| {
                    let Some(args) = args else { return Ok(()) };
                    if markup.borrow().is_none() {
                        return Ok(());
                    }
                    let mut uri = PWSTR::null();
                    args.Request()?.Uri(&mut uri)?;
                    let uri = take_pwstr(uri);
                    let html = match markup.borrow().as_ref() {
                        Some((address, html)) if same_address(address, &uri) => html.clone(),
                        _ => return Ok(()),
                    };
                    markup.borrow_mut().take();
                    let stream = SHCreateMemStream(Some(html.as_bytes()));
                    let response = environment.CreateWebResourceResponse(
                        stream.as_ref(),
                        200,
                        &HSTRING::from("OK"),
                        &HSTRING::from("Content-Type: text/html; charset=utf-8"),
                    )?;
                    args.SetResponse(&response)?;
                    Ok(())
                })),
                &mut token,
            )?;
        }
        Ok(())
    }

    // Opens an address, or shows markup as if it came from it, and answers the command once the page finished.
    pub fn load(&self, id: u64, url: &str, html: Option<String>) {
        *self.markup.borrow_mut() = html.map(|h| (url.to_string(), h));
        *self.loading.borrow_mut() = Some(id);
        if let Err(error) = self.webview.load_url(url) {
            self.loading.borrow_mut().take();
            send(json!({ "id": id, "error": error.to_string() }));
        }
    }

    // Sets the script that runs in every new document before the page's own, in place of the one before.
    pub fn run_first(&self, id: u64, script: &str) {
        let core = self.webview.webview();
        let first = self.first.clone();
        let result = unsafe {
            if let Some(old) = first.borrow_mut().take() {
                let _ = core.RemoveScriptToExecuteOnDocumentCreated(&HSTRING::from(old));
            }
            core.AddScriptToExecuteOnDocumentCreated(
                &HSTRING::from(script),
                &AddScriptToExecuteOnDocumentCreatedCompletedHandler::create(Box::new(move |_, added| {
                    *first.borrow_mut() = Some(added);
                    send(json!({ "id": id }));
                    Ok(())
                })),
            )
        };
        if let Err(error) = result {
            send(json!({ "id": id, "error": error.to_string() }));
        }
    }

    // Runs a script and answers with what it gives, as text. A promise is waited for, and a script that throws answers null.
    pub fn eval(&self, id: u64, script: &str) {
        let wrapped = format!(
            "(function () {{\n\
             var send = function (v) {{ window.ipc.postMessage(JSON.stringify({{ i: {id}, v: v }})); }};\n\
             try {{\n\
               var value = (function () {{\n\
                 return {}\n\
               }})();\n\
               Promise.resolve(value).then(function (v) {{ send(v === undefined || v === null ? null : String(v)); }}, function () {{ send(null); }});\n\
             }} catch (e) {{ send(null); }}\n\
             }})();",
            script.trim()
        );
        if let Err(error) = self.webview.evaluate_script(&wrapped) {
            send(json!({ "id": id, "error": error.to_string() }));
        }
    }
}

// Two addresses are the same page when they differ only by a fragment or a last slash.
fn same_address(a: &str, b: &str) -> bool {
    fn plain(s: &str) -> &str {
        s.split('#').next().unwrap_or(s).trim_end_matches('/')
    }
    plain(a) == plain(b)
}

// The script that keeps pages from writing to the clipboard by themselves.
const CLIPBOARD_GUARD: &str = include_str!("guard.js");

// Keeps a page inside its window: no popup windows, no downloads, no permissions, no other apps opened by a link, no alert windows, and no clipboard writes by the page. An ad on a source page opened a window with a fake bot check before.
unsafe fn guard(core: &ICoreWebView2) -> windows::core::Result<()> {
    let mut token = 0;
    core.add_NewWindowRequested(
        &NewWindowRequestedEventHandler::create(Box::new(|_, args| {
            if let Some(args) = args {
                args.SetHandled(true)?;
            }
            Ok(())
        })),
        &mut token,
    )?;
    core.add_PermissionRequested(
        &PermissionRequestedEventHandler::create(Box::new(|_, args| {
            if let Some(args) = args {
                args.SetState(COREWEBVIEW2_PERMISSION_STATE_DENY)?;
            }
            Ok(())
        })),
        &mut token,
    )?;
    if let Ok(fourth) = core.cast::<ICoreWebView2_4>() {
        fourth.add_DownloadStarting(
            &DownloadStartingEventHandler::create(Box::new(|_, args| {
                if let Some(args) = args {
                    args.SetCancel(true)?;
                    args.SetHandled(true)?;
                }
                Ok(())
            })),
            &mut token,
        )?;
    }
    if let Ok(eighteenth) = core.cast::<ICoreWebView2_18>() {
        eighteenth.add_LaunchingExternalUriScheme(
            &LaunchingExternalUriSchemeEventHandler::create(Box::new(|_, args| {
                if let Some(args) = args {
                    args.SetCancel(true)?;
                }
                Ok(())
            })),
            &mut token,
        )?;
    }
    core.Settings()?.SetAreDefaultScriptDialogsEnabled(false)?;
    core.AddScriptToExecuteOnDocumentCreated(
        &HSTRING::from(CLIPBOARD_GUARD),
        &AddScriptToExecuteOnDocumentCreatedCompletedHandler::create(Box::new(|_, _| Ok(()))),
    )?;
    Ok(())
}
