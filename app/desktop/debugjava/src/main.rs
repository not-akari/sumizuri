// The java of the debug run: the same Java, started inside a program of its own, so Task Manager shows the run as Sumizuri Debug with its red icon and not as the JDK. It takes the command line of java. Whatever it does not run itself, such as asking the version, goes to the real java beside it.
mod stamp;

use jni_sys::*;
use std::ffi::{c_void, CString};
use std::os::windows::ffi::OsStrExt;
use std::path::{Path, PathBuf};
use std::ptr::null_mut;
use windows_sys::Win32::System::LibraryLoader::{GetProcAddress, LoadLibraryW};

// The real java, kept beside this one under another name.
const REAL: &str = "java-real.exe";

// Options of the java launcher whose value is the next argument, which the virtual machine takes joined with an equals sign.
const JOINED: &[&str] = &[
    "--add-opens",
    "--add-exports",
    "--add-reads",
    "--add-modules",
    "--enable-native-access",
    "--limit-modules",
    "--patch-module",
    "--upgrade-module-path",
];

struct Plan {
    options: Vec<String>,
    main: String,
    args: Vec<String>,
}

fn main() {
    let given: Vec<String> = std::env::args().skip(1).collect();
    if given.first().map(String::as_str) == Some("--stamp") {
        std::process::exit(stamp::run(&given[1..]));
    }
    let bin = std::env::current_exe()
        .ok()
        .and_then(|p| p.parent().map(Path::to_path_buf))
        .expect("the folder of java");
    let code = match plan(&expand(&given)) {
        Some(plan) => start(bin, plan),
        None => pass_on(&bin, &given),
    };
    std::process::exit(code);
}

// Options only the java launcher understands, which the real one answers.
fn launcher_only(arg: &str) -> bool {
    matches!(
        arg,
        "-version" | "--version" | "-showversion" | "--show-version" | "-fullversion" | "-help" | "-h" | "-?"
            | "--help" | "-X" | "--help-extra" | "-jar" | "-m" | "--module" | "--dry-run" | "--list-modules"
            | "--describe-module" | "-d" | "--validate-modules" | "--module-path" | "-p"
    ) || arg.starts_with("-XshowSettings")
        || arg.starts_with("-splash:")
        || arg.starts_with("--source")
        || arg.starts_with("--module-path=")
}

// Reads the command line as java does: the options, the main class, then the arguments of the program.
fn plan(args: &[String]) -> Option<Plan> {
    let mut options = Vec::new();
    let mut at = 0;
    while at < args.len() {
        let arg = &args[at];
        if !arg.starts_with('-') {
            break;
        }
        if launcher_only(arg) {
            return None;
        }
        if arg == "-cp" || arg == "-classpath" || arg == "--class-path" {
            options.push(format!("-Djava.class.path={}", args.get(at + 1)?));
            at += 2;
        } else if JOINED.contains(&arg.as_str()) {
            options.push(format!("{arg}={}", args.get(at + 1)?));
            at += 2;
        } else if let Some(path) = arg.strip_prefix("--class-path=") {
            options.push(format!("-Djava.class.path={path}"));
            at += 1;
        } else {
            options.push(arg.clone());
            at += 1;
        }
    }
    let main = args.get(at)?.clone();
    let rest = args[at + 1..].to_vec();
    options.push("-Dsun.java.launcher=SUN_STANDARD".into());
    let mut command = vec![main.clone()];
    command.extend(rest.iter().cloned());
    options.push(format!("-Dsun.java.command={}", command.join(" ")));
    Some(Plan { options, main, args: rest })
}

// Puts the arguments of each @file in its place, as java does for the long command lines Gradle writes to a file.
fn expand(args: &[String]) -> Vec<String> {
    let mut out = Vec::new();
    for arg in args {
        match arg.strip_prefix('@') {
            Some(file) if !file.starts_with('@') => match std::fs::read_to_string(file) {
                Ok(text) => out.extend(split_file(&text)),
                Err(_) => out.push(arg.clone()),
            },
            Some(_) => out.push(arg[1..].to_string()),
            None => out.push(arg.clone()),
        }
    }
    out
}

// The words of an argument file: split at spaces, kept whole in quotes, where a backslash escapes the next letter, and a # starts a comment.
fn split_file(text: &str) -> Vec<String> {
    let mut words = Vec::new();
    let mut word = String::new();
    let mut started = false;
    let mut quote: Option<char> = None;
    let mut letters = text.chars().peekable();
    while let Some(c) = letters.next() {
        match quote {
            Some(q) if c == q => quote = None,
            Some(_) if c == '\\' => match letters.next() {
                Some('n') => word.push('\n'),
                Some('t') => word.push('\t'),
                Some('r') => word.push('\r'),
                Some('f') => word.push('\x0c'),
                Some(other) => word.push(other),
                None => {}
            },
            Some(_) => word.push(c),
            None if c == '"' || c == '\'' => {
                quote = Some(c);
                started = true;
            }
            None if c.is_whitespace() => {
                if started {
                    words.push(std::mem::take(&mut word));
                    started = false;
                }
            }
            None if c == '#' && !started => {
                while let Some(&next) = letters.peek() {
                    if next == '\n' {
                        break;
                    }
                    letters.next();
                }
            }
            None => {
                word.push(c);
                started = true;
            }
        }
    }
    if started {
        words.push(word);
    }
    words
}

fn pass_on(bin: &Path, args: &[String]) -> i32 {
    match std::process::Command::new(bin.join(REAL)).args(args).status() {
        Ok(status) => status.code().unwrap_or(1),
        Err(error) => {
            eprintln!("Could not start {}: {error}", bin.join(REAL).display());
            1
        }
    }
}

// Java runs on a thread with room for a deep stack, as the java launcher does.
fn start(bin: PathBuf, plan: Plan) -> i32 {
    std::thread::Builder::new()
        .name("main".into())
        .stack_size(16 << 20)
        .spawn(move || unsafe { run_java(&bin, plan) })
        .ok()
        .and_then(|thread| thread.join().ok())
        .unwrap_or(1)
}

type CreateVm = unsafe extern "system" fn(*mut *mut JavaVM, *mut *mut c_void, *mut c_void) -> jint;

unsafe fn run_java(bin: &Path, plan: Plan) -> i32 {
    let library: Vec<u16> = bin.join("server").join("jvm.dll").as_os_str().encode_wide().chain(Some(0)).collect();
    let handle = LoadLibraryW(library.as_ptr());
    if handle.is_null() {
        eprintln!("Could not load the Java virtual machine from {}", bin.display());
        return 1;
    }
    let Some(found) = GetProcAddress(handle, c"JNI_CreateJavaVM".as_ptr() as *const u8) else {
        eprintln!("The Java virtual machine has no start call");
        return 1;
    };
    let create: CreateVm = std::mem::transmute(found);
    let texts: Vec<CString> = plan.options.iter().filter_map(|o| CString::new(o.as_str()).ok()).collect();
    let mut options: Vec<JavaVMOption> = texts
        .iter()
        .map(|text| JavaVMOption { optionString: text.as_ptr() as *mut _, extraInfo: null_mut() })
        .collect();
    let mut init = JavaVMInitArgs {
        version: JNI_VERSION_1_8,
        nOptions: options.len() as jint,
        options: options.as_mut_ptr(),
        ignoreUnrecognized: JNI_FALSE,
    };
    let mut vm: *mut JavaVM = null_mut();
    let mut env: *mut c_void = null_mut();
    if create(&mut vm, &mut env, &mut init as *mut JavaVMInitArgs as *mut c_void) != JNI_OK {
        eprintln!("Could not start the Java virtual machine");
        return 1;
    }
    let env = env as *mut JNIEnv;
    // The start call fills both pointers when it works, and they are checked again before they are read.
    if vm.is_null() || (*vm).is_null() || env.is_null() || (*env).is_null() {
        eprintln!("The Java virtual machine gave no way to reach it");
        return 1;
    }
    let calls = **env;
    let failed = || (calls.ExceptionCheck.unwrap())(env) != JNI_FALSE;
    let name = CString::new(plan.main.replace('.', "/")).unwrap_or_default();
    let class = (calls.FindClass.unwrap())(env, name.as_ptr());
    let mut code = 1;
    if !class.is_null() {
        let method = (calls.GetStaticMethodID.unwrap())(env, class, c"main".as_ptr(), c"([Ljava/lang/String;)V".as_ptr());
        if !method.is_null() {
            let strings = (calls.FindClass.unwrap())(env, c"java/lang/String".as_ptr());
            let array = (calls.NewObjectArray.unwrap())(env, plan.args.len() as jsize, strings, null_mut());
            for (at, arg) in plan.args.iter().enumerate() {
                let text = CString::new(arg.as_str()).unwrap_or_default();
                let string = (calls.NewStringUTF.unwrap())(env, text.as_ptr());
                (calls.SetObjectArrayElement.unwrap())(env, array, at as jsize, string);
            }
            let argument = jvalue { l: array };
            (calls.CallStaticVoidMethodA.unwrap())(env, class, method, &argument);
            code = if failed() { 1 } else { 0 };
        }
    }
    if failed() {
        (calls.ExceptionDescribe.unwrap())(env);
    }
    ((**vm).DestroyJavaVM.unwrap())(vm);
    code
}
