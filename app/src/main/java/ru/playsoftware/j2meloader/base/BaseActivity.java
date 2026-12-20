package ru.playsoftware.j2meloader.base;

import static ru.playsoftware.j2meloader.util.Constants.PREF_BLACK_BACKGROUND;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import android.support.annotation.Nullable;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.preference.PreferenceManager;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.compat.result.ActivityResultCallback;
import ru.playsoftware.j2meloader.compat.result.ActivityResultContract;
import ru.playsoftware.j2meloader.compat.result.ActivityResultLauncher;
import ru.playsoftware.j2meloader.compat.result.ActivityResults;

public class BaseActivity extends AppCompatActivity {
	private final ActivityResults results = new ActivityResults(new ActivityResults.Host() {
		@Override
		public Context getContext() {
			return BaseActivity.this;
		}

		@Override
		public void startActivityForResult(Intent intent, int requestCode) {
			BaseActivity.this.startActivityForResult(intent, requestCode);
		}
	});

	@Override
	protected void onCreate(@Nullable Bundle savedInstanceState) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
		if (sp.getBoolean(PREF_BLACK_BACKGROUND, false)) {
			getTheme().applyStyle(R.style.ThemeOverlay_App_Dark, true);
		}
		super.onCreate(savedInstanceState);
	}

	protected <I, O> ActivityResultLauncher<I> registerForActivityResult(
			ActivityResultContract<I, O> contract, ActivityResultCallback<O> callback) {
		return results.register(contract, callback);
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data) {
		if (!results.dispatch(requestCode, resultCode, data)) {
			super.onActivityResult(requestCode, resultCode, data);
		}
	}
}
