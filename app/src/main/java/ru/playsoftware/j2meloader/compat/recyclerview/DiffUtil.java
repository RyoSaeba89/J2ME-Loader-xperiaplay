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
package ru.playsoftware.j2meloader.compat.recyclerview;

import android.support.annotation.NonNull;

/** DiffUtil.ItemCallback appeared in recyclerview 27; stand-in for support 25.4.0. */
public final class DiffUtil {
	private DiffUtil() {
	}

	public abstract static class ItemCallback<T> {
		public abstract boolean areItemsTheSame(@NonNull T oldItem, @NonNull T newItem);

		public abstract boolean areContentsTheSame(@NonNull T oldItem, @NonNull T newItem);
	}
}
