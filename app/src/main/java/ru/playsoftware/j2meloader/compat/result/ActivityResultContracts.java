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
import android.content.pm.PackageManager;
import android.support.v4.content.ContextCompat;

import java.util.HashMap;
import java.util.Map;

public final class ActivityResultContracts {
	private ActivityResultContracts() {
	}

	public static class StartActivityForResult extends ActivityResultContract<Intent, ActivityResult> {
		@Override
		public Intent createIntent(Context context, Intent input) {
			return input;
		}

		@Override
		public ActivityResult parseResult(int resultCode, Intent intent) {
			return new ActivityResult(resultCode, intent);
		}
	}

	/** Android 2.3 grants permissions at install time: answers at once. */
	public static class RequestMultiplePermissions extends ActivityResultContract<String[], Map<String, Boolean>> {
		@Override
		public Intent createIntent(Context context, String[] input) {
			throw new UnsupportedOperationException("runtime permissions need API 23");
		}

		@Override
		public Map<String, Boolean> parseResult(int resultCode, Intent intent) {
			return new HashMap<>();
		}

		@Override
		public Map<String, Boolean> getSynchronousResult(Context context, String[] input) {
			Map<String, Boolean> result = new HashMap<>();
			for (String permission : input) {
				result.put(permission, ContextCompat.checkSelfPermission(context, permission)
						== PackageManager.PERMISSION_GRANTED);
			}
			return result;
		}
	}
}
