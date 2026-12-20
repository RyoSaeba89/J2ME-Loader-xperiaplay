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

import android.support.v7.util.DiffUtil.Callback;
import android.support.v7.widget.RecyclerView;

import java.util.Collections;
import java.util.List;

/**
 * recyclerview 27's ListAdapter for support 25.4.0.
 * shortcut: the diff runs on the main thread (androidx runs it in the background);
 * fine for app lists of a few hundred entries, move to a worker if lists get big.
 */
public abstract class ListAdapter<T, VH extends RecyclerView.ViewHolder> extends RecyclerView.Adapter<VH> {
	private final DiffUtil.ItemCallback<T> callback;
	private List<T> list = Collections.emptyList();

	protected ListAdapter(DiffUtil.ItemCallback<T> callback) {
		this.callback = callback;
	}

	public void submitList(List<T> newList) {
		List<T> oldList = list;
		List<T> next = newList == null ? Collections.<T>emptyList() : Collections.unmodifiableList(newList);
		android.support.v7.util.DiffUtil.DiffResult diff = android.support.v7.util.DiffUtil.calculateDiff(new Callback() {
			@Override
			public int getOldListSize() {
				return oldList.size();
			}

			@Override
			public int getNewListSize() {
				return next.size();
			}

			@Override
			public boolean areItemsTheSame(int oldPos, int newPos) {
				return callback.areItemsTheSame(oldList.get(oldPos), next.get(newPos));
			}

			@Override
			public boolean areContentsTheSame(int oldPos, int newPos) {
				return callback.areContentsTheSame(oldList.get(oldPos), next.get(newPos));
			}
		});
		list = next;
		diff.dispatchUpdatesTo(this);
	}

	public List<T> getCurrentList() {
		return list;
	}

	protected T getItem(int position) {
		return list.get(position);
	}

	@Override
	public int getItemCount() {
		return list.size();
	}
}
