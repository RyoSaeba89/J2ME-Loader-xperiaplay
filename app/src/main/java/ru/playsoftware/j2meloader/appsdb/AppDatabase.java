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

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import java.io.File;
import java.util.concurrent.Callable;

import io.reactivex.Flowable;
import io.reactivex.processors.FlowableProcessor;
import io.reactivex.processors.PublishProcessor;
import ru.playsoftware.j2meloader.EmulatorApplication;

/**
 * Plain SQLite replacement of the Room database (Room needs API 14+).
 * The schema is the one Room exports (schemas/2.json), so the file stays compatible
 * with the upstream app and with its backups.
 */
public class AppDatabase extends SQLiteOpenHelper {
	private static final String TAG = AppDatabase.class.getSimpleName();
	public static final int VERSION = 2;
	static final String APPS = "apps";
	static final String FOLDERS = "folders";
	private static final String IDENTITY_HASH = "e9185daea90ec8907399ef890e57bfe4";

	private final FlowableProcessor<String> invalidation = PublishProcessor.<String>create().toSerialized();
	private final AppItemDao appItemDao = new AppItemDao(this);
	private final AppFolderDao appFolderDao = new AppFolderDao(this);

	private final String path;

	private AppDatabase(String path) {
		super(EmulatorApplication.getInstance(), path, null, VERSION);
		this.path = path;
	}

	/** SQLiteOpenHelper.getDatabaseName() is API 14. */
	@Override
	public String getDatabaseName() {
		return path;
	}

	public AppItemDao appItemDao() {
		return appItemDao;
	}

	public AppFolderDao appFolderDao() {
		return appFolderDao;
	}

	@Override
	public void onCreate(SQLiteDatabase db) {
		createApps(db);
		createFolders(db);
		writeIdentity(db);
	}

	@Override
	public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
		if (oldVersion == 1) {
			// Room auto-migration 1 -> 2
			db.execSQL("ALTER TABLE `apps` ADD COLUMN `folderId` INTEGER NOT NULL DEFAULT 0");
			createFolders(db);
			writeIdentity(db);
			return;
		}
		destructive(db);
	}

	@Override
	public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
		destructive(db);
	}

	private void destructive(SQLiteDatabase db) {
		db.execSQL("DROP TABLE IF EXISTS `apps`");
		db.execSQL("DROP TABLE IF EXISTS `folders`");
		onCreate(db);
	}

	private static void createApps(SQLiteDatabase db) {
		db.execSQL("CREATE TABLE IF NOT EXISTS `apps` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL," +
				" `imagePath` TEXT, `title` TEXT, `author` TEXT, `version` TEXT, `path` TEXT," +
				" `folderId` INTEGER NOT NULL DEFAULT 0)");
		db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_apps_path` ON `apps` (`path`)");
	}

	private static void createFolders(SQLiteDatabase db) {
		db.execSQL("CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL," +
				" `parentId` INTEGER NOT NULL DEFAULT 0, `name` TEXT NOT NULL)");
		db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_folders_parentId_name` ON `folders` (`parentId`, `name`)");
	}

	private static void writeIdentity(SQLiteDatabase db) {
		db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
		db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '" + IDENTITY_HASH + "')");
	}

	/** Emits query() now and again after every write to table (like Room's observable queries). */
	<T> Flowable<T> observe(String table, Callable<T> query) {
		return invalidation.filter(table::equals)
				.startWith(table)
				.onBackpressureLatest()
				.map(t -> query.call());
	}

	void invalidate(String table) {
		invalidation.onNext(table);
	}

	void runInTransaction(Runnable body) {
		SQLiteDatabase db = getWritableDatabase();
		db.beginTransaction();
		try {
			body.run();
			db.setTransactionSuccessful();
		} finally {
			db.endTransaction();
		}
	}

	static synchronized AppDatabase open(String path) {
		File dbFile = new File(path);
		boolean restored = DatabaseBackup.applyPendingRestore(dbFile);
		AppDatabase database = new AppDatabase(path);
		if (restored) {
			try {
				// Open to verify the restored database before the app starts using it
				database.getWritableDatabase();
			} catch (RuntimeException e) {
				Log.e(TAG, "Can't open restored database", e);
				closeQuietly(database);
				if (!DatabaseBackup.rollbackRestore(dbFile)) {
					throw e;
				}
				database = new AppDatabase(path);
			}
		}
		return database;
	}

	private static void closeQuietly(AppDatabase database) {
		try {
			database.close();
		} catch (RuntimeException e) {
			Log.w(TAG, "Can't close database", e);
		}
	}
}
