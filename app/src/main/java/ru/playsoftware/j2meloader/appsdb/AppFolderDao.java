/*
 * Copyright 2018 Nikita Shakarun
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

package ru.playsoftware.j2meloader.appsdb;

import android.content.ContentValues;
import android.database.Cursor;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.Completable;
import io.reactivex.Flowable;
import ru.playsoftware.j2meloader.applist.AppFolder;

/** Hand-written replacement of the Room DAO, same methods. */
public class AppFolderDao {
	private final AppDatabase db;

	AppFolderDao(AppDatabase db) {
		this.db = db;
	}

	public Flowable<List<AppFolder>> getAll() {
		return db.observe(AppDatabase.FOLDERS, this::queryAll);
	}

	public Completable insert(AppFolder folder) {
		return write(() -> {
			ContentValues values = new ContentValues();
			if (folder.getId() != 0) {
				values.put("id", folder.getId());
			}
			values.put("parentId", folder.getParentId());
			values.put("name", folder.getName());
			long id = db.getWritableDatabase().insertOrThrow(AppDatabase.FOLDERS, null, values);
			folder.setId((int) id);
		});
	}

	public Completable rename(int id, String name) {
		return write(() -> {
			ContentValues values = new ContentValues();
			values.put("name", name);
			db.getWritableDatabase().update(AppDatabase.FOLDERS, values, "id = ?",
					new String[]{String.valueOf(id)});
		});
	}

	public Completable delete(AppFolder folder) {
		return write(() -> deleteById(folder.getId()));
	}

	void deleteById(int id) {
		db.getWritableDatabase().delete(AppDatabase.FOLDERS, "id = ?", new String[]{String.valueOf(id)});
		db.invalidate(AppDatabase.FOLDERS);
	}

	private Completable write(Runnable action) {
		return Completable.fromAction(() -> {
			action.run();
			db.invalidate(AppDatabase.FOLDERS);
		});
	}

	private List<AppFolder> queryAll() {
		Cursor c = db.getReadableDatabase()
				.rawQuery("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC", null);
		try {
			List<AppFolder> list = new ArrayList<>(c.getCount());
			int id = c.getColumnIndexOrThrow("id");
			int parentId = c.getColumnIndexOrThrow("parentId");
			int name = c.getColumnIndexOrThrow("name");
			while (c.moveToNext()) {
				AppFolder folder = new AppFolder(c.getString(name));
				folder.setId(c.getInt(id));
				folder.setParentId(c.getInt(parentId));
				list.add(folder);
			}
			return list;
		} finally {
			c.close();
		}
	}
}
