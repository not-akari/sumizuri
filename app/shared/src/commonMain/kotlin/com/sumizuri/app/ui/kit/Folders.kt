package com.sumizuri.app.ui.kit

// Opens a folder in the file manager of the computer, or in the Files app of an iPhone or iPad. It says whether it could.
expect fun openFolder(path: String): Boolean

// Whether this system has a file manager that can be asked to open a folder.
expect fun canOpenFolders(): Boolean

// Whether this folder can be opened, which on an iPhone or iPad is only the folders the Files app shows.
expect fun canOpenFolder(path: String): Boolean
