// The icon and the version of the setup file. The resource compiler comes with Visual Studio, so a build with the GNU tools goes without them.
fn main() {
    println!("cargo:rerun-if-changed=setup.rc");
    println!("cargo:rerun-if-env-changed=SUMIZURI_VERSION");
    if std::env::var("CARGO_CFG_TARGET_ENV").as_deref() == Ok("msvc") {
        let version = std::env::var("SUMIZURI_VERSION").unwrap_or_else(|_| "0.0.0".into());
        let numbers: Vec<String> = version.split(['.', '-']).take(3).map(|it| it.parse::<u32>().unwrap_or(0).to_string()).collect();
        // The version goes into a copy of the resource file, since the resource compiler keeps the backslashes of a quoted text given on its command line.
        let folder = std::path::PathBuf::from(std::env::var("CARGO_MANIFEST_DIR").unwrap());
        let icon = folder.join("../icons/app-icon.ico").display().to_string().replace('\\', "\\\\");
        let text = std::fs::read_to_string(folder.join("setup.rc"))
            .unwrap()
            .replace("../icons/app-icon.ico", &icon)
            .replace("VERSION_TEXT", &format!("\"{version}\""))
            .replace("VERSION_NUMBERS", &format!("{},0", numbers.join(",")));
        let made = std::path::PathBuf::from(std::env::var("OUT_DIR").unwrap()).join("setup.rc");
        std::fs::write(&made, text).unwrap();
        embed_resource::compile(&made, embed_resource::NONE).manifest_optional().unwrap();
    } else {
        println!("cargo:warning=No resource compiler here, so the setup file has no icon or version.");
    }
}
