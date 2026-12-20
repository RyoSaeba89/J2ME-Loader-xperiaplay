/*
 * Copyright 2021 Arman Jussupgaliyev
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.nokia.mid.ui;


import android.content.Context;

import javax.microedition.util.ContextHolder;

// android.text.ClipboardManager: the android.content one is API 11
@SuppressWarnings("deprecation")
public abstract class Clipboard {
	private static final android.text.ClipboardManager clipboardmgr;

	static {
		clipboardmgr = (android.text.ClipboardManager) ContextHolder.getActivity()
				.getSystemService(Context.CLIPBOARD_SERVICE);
	}

	public static void copyToClipboard(String text) {
		clipboardmgr.setText(text);
	}

	public static String copyFromClipboard() {
		CharSequence text = clipboardmgr.hasText() ? clipboardmgr.getText() : null;
		return text == null ? "" : text.toString();
	}
}
