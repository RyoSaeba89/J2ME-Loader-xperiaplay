/*
 * Copyright 2018 Nikita Shakarun
 * Copyright 2020-2023 Yury Kharchenko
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

import static ru.playsoftware.j2meloader.util.Constants.PREF_APP_SORT;
import static ru.playsoftware.j2meloader.util.Constants.PREF_EMULATOR_DIR;

import android.content.Context;
import android.content.SharedPreferences;

import android.support.v7.preference.PreferenceManager;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.reactivex.Completable;
import io.reactivex.CompletableObserver;
import io.reactivex.Flowable;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.functions.Consumer;
import io.reactivex.subjects.BehaviorSubject;
import io.reactivex.subjects.PublishSubject;
import io.reactivex.subjects.Subject;
import io.reactivex.flowables.ConnectableFlowable;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.EmulatorApplication;
import ru.playsoftware.j2meloader.applist.AppFolder;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.AppUtils;

public class AppRepository implements SharedPreferences.OnSharedPreferenceChangeListener {
	// Rx subjects instead of LiveData (androidx.lifecycle needs API 14+)
	private final Subject<List<AppItem>> listLiveData = BehaviorSubject.<List<AppItem>>create().toSerialized();
	private final Subject<List<AppFolder>> foldersLiveData = BehaviorSubject.<List<AppFolder>>create().toSerialized();
	private final Subject<Throwable> errorsLiveData = PublishSubject.<Throwable>create().toSerialized();
	private final CompositeDisposable compositeDisposable = new CompositeDisposable();
	private final ErrorObserver errorObserver = new ErrorObserver(errorsLiveData);
	private final MutableSortSQLiteQuery query = new MutableSortSQLiteQuery();

	private AppDatabase db;
	private AppItemDao appItemDao;
	private AppFolderDao appFolderDao;

	public AppRepository(AppListModel model) {
		if (model.getAppRepository() != null) {
			throw new IllegalStateException("You must get instance from 'AppListModel'");
		}
		Context context = EmulatorApplication.getInstance();
		SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
		preferences.registerOnSharedPreferenceChangeListener(this);
		String emulatorDir = Config.getEmulatorDir();
		File dir = new File(emulatorDir);
		if (dir.isDirectory() && dir.canWrite()) {
			initDb(emulatorDir);
		}
	}

	public void initDb(String path) {
		db = AppDatabase.open(path + Config.APPS_DB_NAME);
		appItemDao = db.appItemDao();
		appFolderDao = db.appFolderDao();
		ConnectableFlowable<List<AppItem>> listConnectableFlowable = appItemDao.getAll(query)
				.subscribeOn(Schedulers.io())
				.publish();
		compositeDisposable.add(listConnectableFlowable
				.firstElement()
				.subscribe(list -> AppUtils.updateDb(this, new ArrayList<>(list)), errorsLiveData::onNext));
		compositeDisposable.add(listConnectableFlowable.subscribe(listLiveData::onNext, errorsLiveData::onNext));
		compositeDisposable.add(listConnectableFlowable.connect());
		compositeDisposable.add(appFolderDao.getAll()
				.subscribeOn(Schedulers.io())
				.subscribe(foldersLiveData::onNext, errorsLiveData::onNext));
	}

	/** Delivers on the main thread; the caller disposes (e.g. in onStop). */
	public Disposable observeApps(Consumer<List<AppItem>> observer) {
		return listLiveData.observeOn(AndroidSchedulers.mainThread()).subscribe(observer);
	}

	public Disposable observeFolders(Consumer<List<AppFolder>> observer) {
		return foldersLiveData.observeOn(AndroidSchedulers.mainThread()).subscribe(observer);
	}

	private void execute(Completable completable) {
		completable.subscribeOn(Schedulers.io()).subscribe(errorObserver);
	}

	public void insert(AppItem item) {
		execute(appItemDao.insert(item));
	}

	public void insert(List<AppItem> items) {
		execute(appItemDao.insert(items));
	}

	public void delete(AppItem item) {
		execute(appItemDao.delete(item));
	}

	public void delete(List<AppItem> items) {
		execute(appItemDao.delete(items));
	}

	public void deleteWithFiles(List<AppItem> items) {
		if (items.isEmpty()) {
			return;
		}
		execute(Completable.fromAction(() -> {
			for (AppItem item : items) {
				AppUtils.deleteApp(item);
			}
		}).andThen(appItemDao.delete(items)));
	}

	public void deleteAll() {
		execute(appItemDao.deleteAll());
	}

	public void renameApp(int id, String title) {
		execute(appItemDao.rename(id, title));
	}

	public void insertFolder(AppFolder folder) {
		execute(appFolderDao.insert(folder));
	}

	public void renameFolder(int id, String name) {
		if (appFolderDao == null) {
			return;
		}
		execute(appFolderDao.rename(id, name));
	}

	public void deleteFolder(AppFolder folder) {
		execute(Completable.fromAction(() -> db.runInTransaction(() -> {
			appItemDao.clearFolder(folder.getId());
			appFolderDao.deleteById(folder.getId());
		})));
	}

	public void moveApp(AppItem item, int folderId) {
		execute(appItemDao.setFolder(item.getId(), folderId));
	}

	public void moveApps(List<AppItem> items, int folderId) {
		if (items.isEmpty()) {
			return;
		}
		List<Integer> ids = new ArrayList<>(items.size());
		for (AppItem item : items) {
			ids.add(item.getId());
		}
		execute(appItemDao.setFolderForIds(ids, folderId));
	}

	public AppItem get(String name, String vendor) {
		return appItemDao.get(name, vendor);
	}

	public AppItem get(int id) {
		return appItemDao.get(id);
	}

	public void close() {
		if (db != null) {
			db.close();
		}
		compositeDisposable.clear();
	}

	@Override
	public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
		if (PREF_APP_SORT.equals(key)) {
			if (query.setSort(sp.getInt(PREF_APP_SORT, 0))) {
				Disposable disposable = appItemDao.getAllSingle(query)
						.subscribeOn(Schedulers.io())
						.subscribe(listLiveData::onNext, errorsLiveData::onNext);
				compositeDisposable.add(disposable);
			}
		} else if (PREF_EMULATOR_DIR.equals(key)) {
			String workDir = sp.getString(key, null);
			if (db != null) {
				if ((workDir + Config.APPS_DB_NAME).equals(db.getDatabaseName())) {
					return;
				}
				close();
			}
			initDb(workDir);
		}
	}

	public Disposable observeErrors(Consumer<Throwable> observer) {
		return errorsLiveData.observeOn(AndroidSchedulers.mainThread()).subscribe(observer);
	}

	public void onWorkDirReady() {
		if (db == null) {
			initDb(Config.getEmulatorDir());
		}
	}

	private static class ErrorObserver implements CompletableObserver {
		private final Subject<Throwable> callback;

		public ErrorObserver(Subject<Throwable> callback) {
			this.callback = callback;
		}

		@Override
		public void onSubscribe(@NotNull Disposable d) {
		}

		@Override
		public void onComplete() {
		}

		@Override
		public void onError(@NotNull Throwable e) {
			callback.onNext(e);
		}
	}
}
