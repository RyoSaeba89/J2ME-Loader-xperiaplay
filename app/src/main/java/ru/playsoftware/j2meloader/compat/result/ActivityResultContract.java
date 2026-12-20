/*
 * Copyright 2026 J2ME Loader contributors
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
package ru.playsoftware.j2meloader.compat.result;

import android.content.Context;
import android.content.Intent;

/** Minimal stand-in for androidx.activity.result (needs API 14+), same names and shape. */
public abstract class ActivityResultContract<I, O> {
	public abstract Intent createIntent(Context context, I input);

	public abstract O parseResult(int resultCode, Intent intent);

	/** Non-null: delivered at once, no activity is started. */
	public O getSynchronousResult(Context context, I input) {
		return null;
	}
}
