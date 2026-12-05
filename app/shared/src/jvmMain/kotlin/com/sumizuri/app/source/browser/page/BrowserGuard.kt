package com.sumizuri.app.source.browser.page

import dev.datlag.kcef.KCEFClient
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.callback.CefBeforeDownloadCallback
import org.cef.callback.CefDownloadItem
import org.cef.callback.CefJSDialogCallback
import org.cef.callback.CefMediaAccessCallback
import org.cef.handler.CefDownloadHandlerAdapter
import org.cef.handler.CefJSDialogHandler
import org.cef.handler.CefJSDialogHandlerAdapter
import org.cef.handler.CefLifeSpanHandlerAdapter
import org.cef.handler.CefPermissionHandler
import org.cef.handler.CefRequestHandlerAdapter
import org.cef.misc.BoolRef

// A script that keeps a page and the frames it makes from writing to the clipboard by themselves. A fake bot check that tells a person to paste a command into Windows needs that write.
internal const val ClipboardGuard = """
(function () {
  var guard = function (w) {
    try {
      if (!w || w.__sumizuriGuard) return;
      Object.defineProperty(w, '__sumizuriGuard', { value: true });
      var refuse = function () { return Promise.reject(new w.DOMException('Blocked', 'NotAllowedError')); };
      var board = w.Clipboard && w.Clipboard.prototype;
      if (board) {
        Object.defineProperty(board, 'writeText', { value: refuse });
        Object.defineProperty(board, 'write', { value: refuse });
      }
      var doc = w.Document.prototype;
      var exec = doc.execCommand;
      Object.defineProperty(doc, 'execCommand', {
        value: function (name) {
          var asked = String(name).toLowerCase();
          if (asked === 'copy' || asked === 'cut') return false;
          return exec.apply(this, arguments);
        },
      });
      var frame = w.HTMLIFrameElement && w.HTMLIFrameElement.prototype;
      ['contentWindow', 'contentDocument'].forEach(function (key) {
        var own = frame && Object.getOwnPropertyDescriptor(frame, key);
        if (!own || !own.get) return;
        Object.defineProperty(frame, key, {
          get: function () {
            var value = own.get.call(this);
            guard(key === 'contentWindow' ? value : value && value.defaultView);
            return value;
          },
        });
      });
    } catch (e) {}
  };
  guard(window);
})();
"""

// Keeps every page of the embedded browser inside it: no popup windows, no links opened in new windows, no downloads and no camera or microphone. An ad on a source page opened a window with a fake bot check before.
internal fun KCEFClient.guard(): KCEFClient {
    addLifeSpanHandler(
        object : CefLifeSpanHandlerAdapter() {
            override fun onBeforePopup(browser: CefBrowser?, frame: CefFrame?, url: String?, name: String?) = true
        },
    )
    addRequestHandler(
        object : CefRequestHandlerAdapter() {
            override fun onOpenURLFromTab(browser: CefBrowser?, frame: CefFrame?, url: String?, gesture: Boolean) = true
        },
    )
    // A download that is never let go on is dropped.
    addDownloadHandler(
        object : CefDownloadHandlerAdapter() {
            override fun onBeforeDownload(
                browser: CefBrowser?,
                item: CefDownloadItem?,
                name: String?,
                callback: CefBeforeDownloadCallback?,
            ) = Unit
        },
    )
    addPermissionHandler(
        object : CefPermissionHandler {
            override fun onRequestMediaAccessPermission(
                browser: CefBrowser?,
                frame: CefFrame?,
                origin: String?,
                permissions: Int,
                callback: CefMediaAccessCallback?,
            ): Boolean {
                callback?.Cancel()
                return true
            }
        },
    )
    return this
}

// Keeps a page nobody sees from showing alerts and questions, which would come up as windows of their own.
internal fun KCEFClient.quietDialogs(): KCEFClient {
    addJSDialogHandler(
        object : CefJSDialogHandlerAdapter() {
            override fun onJSDialog(
                browser: CefBrowser?,
                origin: String?,
                type: CefJSDialogHandler.JSDialogType?,
                text: String?,
                prompt: String?,
                callback: CefJSDialogCallback?,
                suppress: BoolRef?,
            ): Boolean {
                suppress?.set(true)
                return false
            }

            override fun onBeforeUnloadDialog(
                browser: CefBrowser?,
                text: String?,
                reload: Boolean,
                callback: CefJSDialogCallback?,
            ): Boolean {
                callback?.Continue(true, "")
                return true
            }
        },
    )
    return this
}

// Puts the clipboard guard in a frame as it starts, before the scripts of the page run.
internal fun CefFrame.guardClipboard() = executeJavaScript(ClipboardGuard, url, 0)
