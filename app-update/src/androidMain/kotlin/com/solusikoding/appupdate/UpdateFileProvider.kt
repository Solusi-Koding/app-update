package com.solusikoding.appupdate

import androidx.core.content.FileProvider

/** Its own class, because the manifest merger allows only one provider per class name and the app may have a FileProvider. */
internal class UpdateFileProvider : FileProvider()
