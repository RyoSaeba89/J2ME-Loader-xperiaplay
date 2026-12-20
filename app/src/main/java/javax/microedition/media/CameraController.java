/*
 * Copyright 2022 Nikita Shakarun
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

package javax.microedition.media;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.hardware.Camera;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/** Camera capture on the pre-Lollipop android.hardware.Camera API (Android 2.3 port). */
@SuppressWarnings("deprecation")
public class CameraController {
	private static final int FRAME_WIDTH = 640;
	private static final int FRAME_HEIGHT = 480;

	public interface FrameListener {
		void onFrame(Bitmap frame);
	}

	private final Handler handler = new Handler(Looper.getMainLooper());
	private Camera camera;
	private FrameListener frameListener;
	private int sourceWidth = FRAME_WIDTH;
	private int sourceHeight = FRAME_HEIGHT;
	private byte[] snapshot;
	private boolean snapshotDone;
	private final Object monitor = new Object();

	public void setUp(SurfaceView view) {
		SurfaceHolder holder = view.getHolder();
		holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS); // required before Android 3.0
		holder.addCallback(new SurfaceHolder.Callback() {
			@Override
			public void surfaceCreated(SurfaceHolder holder) {
				open(holder);
			}

			@Override
			public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

			@Override
			public void surfaceDestroyed(SurfaceHolder holder) {
				tearDown();
			}
		});
	}

	public void setUp(FrameListener listener) {
		synchronized (this) {
			frameListener = listener;
		}
		handler.post(() -> open(null));
	}

	private synchronized void open(SurfaceHolder holder) {
		try {
			if (camera == null) {
				camera = Camera.open();
				if (camera == null) {
					return; // no back camera
				}
				Camera.Parameters params = camera.getParameters();
				Camera.Size size = closestLower(params.getSupportedPreviewSizes());
				if (size != null) {
					params.setPreviewSize(size.width, size.height);
				}
				Camera.Size pic = closestLower(params.getSupportedPictureSizes());
				if (pic != null) {
					params.setPictureSize(pic.width, pic.height);
				}
				params.setPictureFormat(ImageFormat.JPEG);
				camera.setParameters(params);
				Camera.Size actual = camera.getParameters().getPreviewSize();
				sourceWidth = actual.width;
				sourceHeight = actual.height;
			}
			if (holder != null) {
				camera.setPreviewDisplay(holder);
			}
			if (frameListener != null) {
				camera.setPreviewCallback(this::onPreviewFrame);
			}
			camera.startPreview();
		} catch (IOException | RuntimeException e) {
			e.printStackTrace();
			releaseCamera();
		}
	}

	private static Camera.Size closestLower(List<Camera.Size> sizes) {
		Camera.Size best = null;
		if (sizes == null) {
			return null;
		}
		for (Camera.Size s : sizes) {
			if (s.width <= FRAME_WIDTH && s.height <= FRAME_HEIGHT
					&& (best == null || s.width * s.height > best.width * best.height)) {
				best = s;
			}
		}
		return best != null ? best : sizes.get(0);
	}

	private void onPreviewFrame(byte[] data, Camera cam) {
		FrameListener listener;
		synchronized (this) {
			listener = frameListener;
		}
		if (listener == null || data == null) {
			return;
		}
		Bitmap frame = decodeNv21(data, sourceWidth, sourceHeight, 80);
		if (frame != null) {
			listener.onFrame(frame);
		}
	}

	private static Bitmap decodeNv21(byte[] data, int width, int height, int quality) {
		YuvImage yuv = new YuvImage(data, ImageFormat.NV21, width, height, null);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (!yuv.compressToJpeg(new Rect(0, 0, width, height), quality, out)) {
			return null;
		}
		byte[] jpeg = out.toByteArray();
		return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
	}

	public int getSourceWidth() {
		return sourceWidth;
	}

	public int getSourceHeight() {
		return sourceHeight;
	}

	public byte[] getSnapshot(String imageType) {
		synchronized (monitor) {
			snapshot = null;
			snapshotDone = false;
		}
		handler.post(() -> {
			Camera cam;
			synchronized (this) {
				cam = camera;
			}
			if (cam == null) {
				finishSnapshot(null);
				return;
			}
			try {
				cam.takePicture(null, null, (data, c) -> {
					finishSnapshot(data == null ? null : toSnapshot(data, imageType));
					try {
						c.startPreview(); // preview stops after takePicture
					} catch (RuntimeException e) {
						e.printStackTrace();
					}
				});
			} catch (RuntimeException e) {
				e.printStackTrace();
				finishSnapshot(null);
			}
		});
		synchronized (monitor) {
			while (!snapshotDone) {
				try {
					monitor.wait();
				} catch (InterruptedException e) {
					e.printStackTrace();
					break;
				}
			}
			return snapshot;
		}
	}

	private void finishSnapshot(byte[] data) {
		synchronized (monitor) {
			snapshot = data;
			snapshotDone = true;
			monitor.notifyAll();
		}
	}

	private static byte[] toSnapshot(byte[] jpegData, String imageType) {
		if (isJpeg(imageType)) {
			return jpegData;
		}
		Bitmap bmp = BitmapFactory.decodeByteArray(jpegData, 0, jpegData.length);
		if (bmp == null) {
			return null;
		}
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		boolean ok = bmp.compress(Bitmap.CompressFormat.PNG, 90, stream);
		bmp.recycle();
		return ok ? stream.toByteArray() : null;
	}

	private static boolean isJpeg(String imageType) {
		return imageType != null && (imageType.contains("jpeg") || imageType.contains("jpg"));
	}

	private synchronized void releaseCamera() {
		if (camera != null) {
			camera.setPreviewCallback(null);
			camera.stopPreview();
			camera.release();
			camera = null;
		}
	}

	public synchronized void tearDown() {
		frameListener = null;
		handler.post(this::releaseCamera);
	}
}
