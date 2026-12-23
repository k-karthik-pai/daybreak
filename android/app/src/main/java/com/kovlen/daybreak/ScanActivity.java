package com.kovlen.daybreak;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.kovlen.daybreak.Ui.*;

@SuppressWarnings("deprecation")
public final class ScanActivity extends Activity implements TextureView.SurfaceTextureListener {
    static final String REFERENCE = "reference";
    private static final int CAMERA_ACCESS = 40;
    private final ExecutorService scanner = Executors.newSingleThreadExecutor();
    private Camera camera;
    private TextureView preview;
    private TextView message;
    private TextView shutter;
    private TextView torch;
    private boolean registration;
    private boolean photo;
    private int hunt;
    private String reference;
    private boolean resumed;
    private boolean scanning;
    private int width;
    private int height;
    private boolean turned;

    static Intent intent(Context context, Alarm alarm, Alarm.Mission kind, boolean registration) {
        return new Intent(context, ScanActivity.class).putExtra("photo", kind == Alarm.Mission.PHOTO)
                .putExtra(REFERENCE, alarm.referenceFor(kind)).putExtra("registration", registration);
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        hunt = getIntent().getIntExtra("hunt", -1);
        registration = getIntent().getBooleanExtra("registration", false);
        photo = hunt >= 0 || getIntent().getBooleanExtra("photo", false);
        reference = getIntent().getStringExtra(REFERENCE);
        buildUi();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_ACCESS);
        }
    }

    private void buildUi() {
        LinearLayout root = column(this);
        LinearLayout header = row(this);
        pad(header, 21, 12, 21, 12);
        header.addView(iconButton(this, "back", "Close camera", this::finish));
        TextView title = text(this, hunt >= 0 ? "Find something " + ColorHunt.COLORS[hunt] : registration ? "Save a reference" : photo ? "Match the photo" : "Scan your barcode", 22, TEXT, MEDIUM);
        pad(title, 13, 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        add(root, header);

        FrameLayout cameraArea = new FrameLayout(this);
        cameraArea.setBackgroundColor(Color.BLACK);
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        cameraArea.addView(preview, new FrameLayout.LayoutParams(FILL, FILL));
        cameraArea.addView(new Guide(this), new FrameLayout.LayoutParams(FILL, FILL));
        root.addView(cameraArea, new LinearLayout.LayoutParams(FILL, 0, 1));

        LinearLayout controls = column(this);
        pad(controls, 22, 14, 22, 13);
        message = text(this, hunt >= 0 ? "Fill the center of the frame with your item." : photo ? "Center a well-lit scene with clear details." : "Center the barcode or QR code in the frame.", 14, MUTED, REGULAR);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(controls, message);
        if (photo) {
            gap(controls, 11);
            shutter = button(this, hunt >= 0 ? "Check color" : registration ? "Save photo reference" : "Check photo", true, this::takeSnapshot);
            add(controls, shutter);
        }
        torch = button(this, "Turn on torch", false, this::toggleTorch);
        torch.setVisibility(View.GONE);
        gap(controls, 7);
        add(controls, torch);
        add(root, controls);
        install(this, root);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (preview.isAvailable()) open(preview.getSurfaceTexture());
    }

    @Override protected void onPause() {
        resumed = false;
        close();
        super.onPause();
    }

    @Override protected void onDestroy() {
        scanner.shutdownNow();
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != CAMERA_ACCESS) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            if (preview.isAvailable()) open(preview.getSurfaceTexture());
        } else {
            message.setText("Allow camera access in Android settings to use this mission.");
            if (shutter != null) shutter.setEnabled(false);
        }
    }

    private void open(SurfaceTexture surface) {
        if (!resumed || surface == null || camera != null
                || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            int id = backCameraId();
            if (id < 0) {
                message.setText("This device has no rear camera.");
                if (shutter != null) shutter.setEnabled(false);
                return;
            }
            camera = Camera.open(id);
            Camera.CameraInfo info = new Camera.CameraInfo();
            Camera.getCameraInfo(id, info);
            int rotation = getWindowManager().getDefaultDisplay().getRotation() * 90;
            int orientation = (info.orientation - rotation + 360) % 360;
            turned = orientation % 180 != 0;
            camera.setDisplayOrientation(orientation);
            Camera.Parameters parameters = camera.getParameters();
            Camera.Size size = chooseSize(parameters.getSupportedPreviewSizes());
            width = size.width;
            height = size.height;
            parameters.setPreviewSize(width, height);
            parameters.setPreviewFormat(ImageFormat.NV21);
            List<String> focus = parameters.getSupportedFocusModes();
            if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(parameters);
            List<String> flashes = parameters.getSupportedFlashModes();
            torch.setVisibility(flashes != null && flashes.contains(Camera.Parameters.FLASH_MODE_TORCH) ? View.VISIBLE : View.GONE);
            torch.setText("Turn on torch");
            camera.setPreviewTexture(surface);
            camera.startPreview();
            resizePreview();
            if (shutter != null) shutter.setEnabled(true);
            if (!photo) queueBarcode();
        } catch (IOException | RuntimeException error) {
            close();
            message.setText("Camera unavailable. Close this screen and try again.");
            if (shutter != null) shutter.setEnabled(false);
        }
    }

    private int backCameraId() {
        Camera.CameraInfo info = new Camera.CameraInfo();
        for (int index = 0; index < Camera.getNumberOfCameras(); index++) {
            Camera.getCameraInfo(index, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) return index;
        }
        return -1;
    }

    private Camera.Size chooseSize(List<Camera.Size> sizes) {
        Camera.Size best = sizes.get(0);
        int score = Integer.MAX_VALUE;
        for (Camera.Size size : sizes) {
            int distance = Math.abs(size.width - 960) + Math.abs(size.height - 720);
            if (distance < score) {
                best = size;
                score = distance;
            }
        }
        return best;
    }

    private void resizePreview() {
        float viewWidth = preview.getWidth();
        float viewHeight = preview.getHeight();
        if (camera == null || viewWidth == 0 || viewHeight == 0) return;
        int imageWidth = turned ? height : width;
        int imageHeight = turned ? width : height;
        float scale = Math.max(viewWidth / imageWidth, viewHeight / imageHeight);
        Matrix transform = new Matrix();
        transform.setScale(imageWidth * scale / viewWidth, imageHeight * scale / viewHeight, viewWidth / 2, viewHeight / 2);
        preview.setTransform(transform);
        preview.invalidate();
    }

    private void close() {
        if (camera == null) return;
        camera.setOneShotPreviewCallback(null);
        camera.stopPreview();
        camera.release();
        camera = null;
        scanning = false;
    }

    private void toggleTorch() {
        if (camera == null) return;
        try {
            Camera.Parameters params = camera.getParameters();
            boolean on = Camera.Parameters.FLASH_MODE_TORCH.equals(params.getFlashMode());
            params.setFlashMode(on ? Camera.Parameters.FLASH_MODE_OFF : Camera.Parameters.FLASH_MODE_TORCH);
            camera.setParameters(params);
            torch.setText(on ? "Turn on torch" : "Turn off torch");
        } catch (RuntimeException error) {
            message.setText("Torch unavailable on this device.");
        }
    }

    private void queueBarcode() {
        if (camera == null) return;
        int frameWidth = width;
        int frameHeight = height;
        camera.setOneShotPreviewCallback((bytes, owner) -> scanner.execute(() -> {
            String barcode = decodeBarcode(bytes, frameWidth, frameHeight);
            runOnUiThread(() -> {
                if (camera != owner || !resumed) return;
                if (barcode == null) {
                    queueBarcode();
                } else if (registration || digest(barcode).equals(reference)) {
                    succeed(digest(barcode));
                } else {
                    message.setText("That code doesn't match the saved reference.");
                    preview.postDelayed(() -> { if (camera == owner) queueBarcode(); }, 500);
                }
            });
        }));
    }

    private String decodeBarcode(byte[] bytes, int w, int h) {
        if (bytes == null || bytes.length < w * h) return null;
        MultiFormatReader reader = new MultiFormatReader();
        reader.setHints(Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE));
        int side = Math.min(w, h) * 84 / 100;
        int left = (w - side) / 2;
        int top = (h - side) / 2;
        PlanarYUVLuminanceSource source = new PlanarYUVLuminanceSource(bytes, w, h, left, top, side, side, false);
        String value = decode(reader, source);
        if (value == null) {
            byte[] rotated = new byte[side * side];
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) rotated[x * side + side - 1 - y] = bytes[(top + y) * w + left + x];
            }
            value = decode(reader, new PlanarYUVLuminanceSource(rotated, side, side, 0, 0, side, side, false));
        }
        return value == null || value.isEmpty() || value.length() > 4096 ? null : value;
    }

    private String decode(MultiFormatReader reader, PlanarYUVLuminanceSource source) {
        try {
            return reader.decodeWithState(new BinaryBitmap(new HybridBinarizer(source))).getText();
        } catch (ReaderException error) {
            return null;
        } finally {
            reader.reset();
        }
    }

    private void takeSnapshot() {
        if (camera == null || scanning) return;
        scanning = true;
        int frameWidth = width;
        int frameHeight = height;
        camera.setOneShotPreviewCallback((bytes, owner) -> scanner.execute(() -> {
            if (hunt >= 0) {
                boolean match = ColorHunt.matches(bytes, frameWidth, frameHeight, hunt);
                runOnUiThread(() -> {
                    if (camera != owner || !resumed) return;
                    scanning = false;
                    if (match) succeed("");
                    else message.setText("Try a stronger color in good light.");
                });
                return;
            }
            byte[] signature = bytes == null || bytes.length < frameWidth * frameHeight * 3 / 2 ? null
                    : PhotoReference.capture(bytes, frameWidth, frameHeight);
            boolean matched = signature != null && (registration || PhotoReference.matches(reference, signature));
            runOnUiThread(() -> {
                if (camera != owner || !resumed) return;
                scanning = false;
                if (matched) succeed(registration ? PhotoReference.encode(signature) : "");
                else message.setText(signature == null ? "Use more light or choose a scene with more detail."
                        : "The scene didn't match. Try the same angle and distance.");
            });
        }));
    }

    private static String digest(String raw) {
        try {
            return java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private void succeed(String value) {
        setResult(RESULT_OK, new Intent().putExtra(REFERENCE, value));
        finish();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { open(surface); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) { resizePreview(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { close(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}

    private final class Guide extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Guide(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float imageShortSide = camera != null && width > 0 && height > 0
                    ? Math.max(w / (turned ? height : width), h / (turned ? width : height)) * Math.min(width, height)
                    : Math.min(w, h);
            float radius = Math.min(Math.min(w, h) * .46f, imageShortSide * (photo ? .34f : .42f));
            float left = w / 2 - radius;
            float right = w / 2 + radius;
            float top = h / 2 - radius;
            float bottom = h / 2 + radius;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x90000000);
            canvas.drawRect(0, 0, w, top, paint);
            canvas.drawRect(0, bottom, w, h, paint);
            canvas.drawRect(0, top, left, bottom, paint);
            canvas.drawRect(right, top, w, bottom, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(AMBER);
            paint.setStrokeWidth(dp(getContext(), 2));
            canvas.drawRoundRect(left, top, right, bottom, dp(getContext(), 10), dp(getContext(), 10), paint);
        }
    }
}
