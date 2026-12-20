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
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.Completable;
import io.reactivex.Flowable;
import io.reactivex.Single;
import ru.playsoftware.j2meloader.applist.AppItem;

/** Hand-written replacement of the Room DAO, same methods. */
public class AppItemDao {
	private final AppDatabase db;

	AppItemDao(AppDatabase db) {
		this.db = db;
	}

	public Flowable<List<AppItem>> getAll(MutableSortSQLiteQuery query) {
		return db.observe(AppDatabase.APPS, () -> query(query.getSql()));
	}

	public Single<List<AppItem>> getAllSingle(MutableSortSQLiteQuery query) {
		return Single.fromCallable(() -> query(query.getSql()));
	}

	public Completable insert(AppItem item) {
		return write(() -> insert(db.getWritableDatabase(), item, SQLiteDatabase.CONFLICT_REPLACE));
	}

	public Completable insert(List<AppItem> items) {
		return write(() -> db.runInTransaction(() -> {
			SQLiteDatabase sql = db.getWritableDatabase();
			for (AppItem item : items) {
				insert(sql, item, SQLiteDatabase.CONFLICT_IGNORE);
			}
		}));
	}

	public Completable delete(AppItem item) {
		return write(() -> deleteById(item.getId()));
	}

	public Completable delete(List<AppItem> items) {
		return write(() -> db.runInTransaction(() -> {
			for (AppItem item : items) {
				deleteById(item.getId());
			}
		}));
	}

	public Completable deleteAll() {
		return write(() -> db.getWritableDatabase().delete(AppDatabase.APPS, null, null));
	}

	public Completable setFolder(int id, int folderId) {
		return write(() -> update(id, "folderId", folderId));
	}

	public Completable setFolderForIds(List<Integer> ids, int folderId) {
		return write(() -> db.runInTransaction(() -> {
			for (int id : ids) {
				update(id, "folderId", folderId);
			}
		}));
	}

	public Completable rename(int id, String title) {
		return write(() -> {
			ContentValues values = new ContentValues();
			values.put("title", title);
			db.getWritableDatabase().update(AppDatabase.APPS, values, "id = ?", args(id));
		});
	}

	void clearFolder(int folderId) {
		ContentValues values = new ContentValues();
		values.put("folderId", 0);
		db.getWritableDatabase().update(AppDatabase.APPS, values, "folderId = ?", args(folderId));
		db.invalidate(AppDatabase.APPS);
	}

	public AppItem get(String name, String vendor) {
		List<AppItem> list = query("SELECT * FROM apps WHERE title = ? AND author = ?", name, vendor);
		return list.isEmpty() ? null : list.get(0);
	}

	public AppItem get(int id) {
		List<AppItem> list = query("SELECT * FROM apps WHERE id = ?", String.valueOf(id));
		return list.isEmpty() ? null : list.get(0);
	}

	private Completable write(Runnable action) {
		return Completable.fromAction(() -> {
			action.run();
			db.invalidate(AppDatabase.APPS);
		});
	}

	private void update(int id, String column, int value) {
		ContentValues values = new ContentValues();
		values.put(column, value);
		db.getWritableDatabase().update(AppDatabase.APPS, values, "id = ?", args(id));
	}

	private void deleteById(int id) {
		db.getWritableDatabase().delete(AppDatabase.APPS, "id = ?", args(id));
	}

	private static String[] args(int id) {
		return new String[]{String.valueOf(id)};
	}

	private static void insert(SQLiteDatabase sql, AppItem item, int conflict) {
		ContentValues values = new ContentValues();
		if (item.getId() != 0) {
			values.put("id", item.getId());
		}
		values.put("imagePath", item.getImagePath());
		values.put("title", item.getTitle());
		values.put("author", item.getAuthor());
		values.put("version", item.getVersion());
		values.put("path", item.getPath());
		values.put("folderId", item.getFolderId());
		long id = sql.insertWithOnConflict(AppDatabase.APPS, null, values, conflict);
		if (id > 0 && item.getId() == 0) {
			item.setId((int) id);
		}
	}

	private List<AppItem> query(String sql, String... args) {
		Cursor c = db.getReadableDatabase().rawQuery(sql, args);
		try {
			List<AppItem> list = new ArrayList<>(c.getCount());
			int id = c.getColumnIndexOrThrow("id");
			int imagePath = c.getColumnIndexOrThrow("imagePath");
			int title = c.getColumnIndexOrThrow("title");
			int author = c.getColumnIndexOrThrow("author");
			int version = c.getColumnIndexOrThrow("version");
			int path = c.getColumnIndexOrThrow("path");
			int folderId = c.getColumnIndexOrThrow("folderId");
			while (c.moveToNext()) {
				AppItem item = new AppItem(c.getString(path), c.getString(title),
						c.getString(author), c.getString(version));
				item.setId(c.getInt(id));
				item.setImagePath(c.getString(imagePath));
				item.setFolderId(c.getInt(folderId));
				list.add(item);
			}
			return list;
		} finally {
			c.close();
		}
	}
}
