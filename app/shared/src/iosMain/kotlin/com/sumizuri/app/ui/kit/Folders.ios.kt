package com.sumizuri.app.ui.kit

import com.sumizuri.app.data.storage.visibleFolder
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

// The Files app opens at a folder given by this kind of link, in place of file://.
private const val FilesLink = "shareddocuments://"

// Only the Documents folder of the app and what is in it show in the Files app. The rest of the files of the app stay hidden.
actual fun openFolder(path: String): Boolean {
    if (!canOpenFolder(path)) return false
    val link = NSURL.fileURLWithPath(path, isDirectory = true).absoluteString ?: return false
    val url = NSURL.URLWithString(FilesLink + link.removePrefix("file://")) ?: return false
    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any?>(), completionHandler = null)
    return true
}

actual fun canOpenFolders(): Boolean = false

actual fun canOpenFolder(path: String): Boolean = visibleFolder()?.toString()?.let { path.startsWith(it) } == true
