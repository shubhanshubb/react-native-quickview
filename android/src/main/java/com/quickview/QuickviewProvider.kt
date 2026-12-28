package com.quickview

import androidx.core.content.FileProvider

// A subclass, so this never clashes with the host app's own FileProvider.
class QuickviewProvider : FileProvider()
