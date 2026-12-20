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
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;

/**
 * Per-host registry: hosts (activity/fragment) forward onActivityResult to dispatch().
 * shortcut: callbacks are not restored after the process is killed while the picked activity
 * is on top (androidx restores them); fine for file pickers.
 */
public class ActivityResults {
	public interface Host {
		Context getContext();

		void startActivityForResult(Intent intent, int requestCode);
	}

	private static final int FIRST_CODE = 0x7100; // fits fragments' 16-bit request codes
	private final Host host;
	private final SparseArray<Pending<?>> pending = new SparseArray<>();

	public ActivityResults(Host host) {
		this.host = host;
	}

	public <I, O> ActivityResultLauncher<I> register(ActivityResultContract<I, O> contract,
													 ActivityResultCallback<O> callback) {
		int code = FIRST_CODE + pending.size();
		pending.put(code, new Pending<>(contract, callback));
		return input -> {
			Context context = host.getContext();
			O sync = contract.getSynchronousResult(context, input);
			if (sync != null) {
				// posted like AndroidX: callers launch from onCreate before their fields are set
				new Handler(Looper.getMainLooper()).post(() -> callback.onActivityResult(sync));
				return;
			}
			host.startActivityForResult(contract.createIntent(context, input), code);
		};
	}

	/** @return true if the result belonged to a registered launcher */
	public boolean dispatch(int requestCode, int resultCode, Intent data) {
		Pending<?> p = pending.get(requestCode);
		if (p == null) {
			return false;
		}
		p.deliver(resultCode, data);
		return true;
	}

	private static class Pending<O> {
		final ActivityResultContract<?, O> contract;
		final ActivityResultCallback<O> callback;

		Pending(ActivityResultContract<?, O> contract, ActivityResultCallback<O> callback) {
			this.contract = contract;
			this.callback = callback;
		}

		void deliver(int resultCode, Intent data) {
			callback.onActivityResult(contract.parseResult(resultCode, data));
		}
	}
}
