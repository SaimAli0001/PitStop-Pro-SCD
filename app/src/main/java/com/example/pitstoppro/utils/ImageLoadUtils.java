package com.example.pitstoppro.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.widget.ImageView;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Helpers for temporary capture files, permanent vehicle_photos/receipts storage, and EXIF-safe decoding. */
public final class ImageLoadUtils {
    private static final String CAPTURES_DIR = "captures";
    public static final String VEHICLE_PHOTOS_DIR = "vehicle_photos";
    public static final String RECEIPTS_DIR = "receipts";
    private static final int MAX_DECODE_DIM = 1280;

    private ImageLoadUtils() {}

    /**
     * Returns (and creates if missing) the temporary camera/picker captures directory under cache.
     *
     * @param context Android context providing the cache directory
     * @return captures subdirectory
     */
    public static File getCapturesDir(Context context) {
        return ensureSubDir(context.getCacheDir(), CAPTURES_DIR);
    }

    /**
     * Returns (and creates if missing) the permanent vehicle photos directory under internal files.
     *
     * @param context Android context providing the files directory
     * @return permanent {@value #VEHICLE_PHOTOS_DIR} subdirectory
     */
    public static File getVehiclePhotosDir(Context context) {
        return ensureSubDir(context.getFilesDir(), VEHICLE_PHOTOS_DIR);
    }

    /**
     * Returns (and creates if missing) the permanent receipt images directory under internal files.
     *
     * @param context Android context providing the files directory
     * @return permanent {@value #RECEIPTS_DIR} subdirectory
     */
    public static File getReceiptsDir(Context context) {
        return ensureSubDir(context.getFilesDir(), RECEIPTS_DIR);
    }

    private static File ensureSubDir(File base, String child) {
        File dir = new File(base, child);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    /** Copies a staged cache image into permanent internal filesDir/vehicle_photos/ storage. */
    public static String promoteVehiclePhotoToPermanent(Context context, String sourcePath) {
        return promoteToPermanentDir(getVehiclePhotosDir(context), "veh_", sourcePath);
    }

    /** Copies a staged cache receipt image into permanent internal filesDir/receipts/ storage. */
    public static String promoteReceiptToPermanent(Context context, String sourcePath) {
        return promoteToPermanentDir(getReceiptsDir(context), "rcpt_", sourcePath);
    }

    private static String promoteToPermanentDir(File targetDir, String prefix, String sourcePath) {
        if (sourcePath == null || sourcePath.trim().isEmpty()) return null;
        File src = new File(sourcePath);
        if (!src.exists() || src.length() == 0) return null;
        if (src.getParentFile() != null && src.getParentFile().equals(targetDir)) {
            return src.getAbsolutePath();
        }
        File dest = new File(targetDir, prefix + System.currentTimeMillis() + ".jpg");
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
            }
            out.flush();
            return dest.getAbsolutePath();
        } catch (Exception e) {
            deleteQuietly(dest);
            return sourcePath;
        }
    }

    /**
     * Deletes the file at {@code path} if non-blank and present; ignores {@code null} or blank paths.
     *
     * @param path absolute file path to delete, or {@code null}
     */
    public static void deleteFileByPath(String path) {
        if (path == null || path.trim().isEmpty()) return;
        deleteQuietly(new File(path));
    }

    /**
     * Deletes all files inside permanent vehicle photos, permanent receipts, and the session
     * captures cache directory.
     *
     * @param context Android context providing internal file and cache directories
     */
    public static void clearAllPermanentMedia(Context context) {
        clearDir(getVehiclePhotosDir(context));
        clearDir(getReceiptsDir(context));
        clearSessionPhotoCache(context);
    }

    private static void clearDir(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) deleteQuietly(f);
        }
    }

    /**
     * Creates a temporary JPEG file inside the captures cache directory.
     *
     * @param context Android context providing the captures directory
     * @param prefix filename prefix prepended before an underscore and unique suffix
     * @return newly created temporary file
     * @throws IOException if the temporary file cannot be created
     */
    public static File createTempCameraFile(Context context, String prefix) throws IOException {
        return File.createTempFile(prefix + "_", ".jpg", getCapturesDir(context));
    }

    /**
     * Exposes {@code file} via the app's configured {@link FileProvider} authority
     * ({@code <packageName>.fileprovider}).
     *
     * @param context Android context providing the package name
     * @param file file to share via content URI
     * @return content {@link Uri} granting access through {@link FileProvider}
     */
    public static Uri getUriForFile(Context context, File file) {
        return FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                file);
    }

    /**
     * Copies content from {@code sourceUri} into a new temporary JPEG file in the captures cache.
     * Cleans up the destination file and returns {@code null} on failure.
     *
     * @param context Android context providing the {@link android.content.ContentResolver} and cache dir
     * @param sourceUri source content URI to copy
     * @param prefix filename prefix for the cached temporary file
     * @return absolute path to the copied cache file, or {@code null} if copying failed
     */
    public static String copyUriToSessionCache(Context context, Uri sourceUri, String prefix) {
        if (sourceUri == null) return null;
        File dest;
        try {
            dest = createTempCameraFile(context, prefix);
        } catch (IOException e) {
            return null;
        }
        try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
             FileOutputStream out = new FileOutputStream(dest)) {
            if (in == null) {
                deleteQuietly(dest);
                return null;
            }
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
            }
            out.flush();
            return dest.getAbsolutePath();
        } catch (Exception e) {
            deleteQuietly(dest);
            return null;
        }
    }

    /**
     * Decodes a local image file downsampled to at most 1280 px per side,
     * applies EXIF rotation if needed, and assigns the resulting bitmap to {@code target}.
     *
     * @param target destination {@link ImageView}
     * @param filePath absolute path to the image file
     * @return {@code true} if the image was decoded and displayed; {@code false} otherwise
     */
    public static boolean loadPhotoIntoImageView(ImageView target, String filePath) {
        if (target == null || filePath == null || filePath.trim().isEmpty()) {
            return false;
        }
        File file = new File(filePath);
        if (!file.exists() || file.length() == 0) {
            return false;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(filePath, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return false;
        }

        int sampleSize = 1;
        while ((bounds.outWidth / sampleSize) > MAX_DECODE_DIM
                || (bounds.outHeight / sampleSize) > MAX_DECODE_DIM) {
            sampleSize *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize;
        Bitmap bmp = BitmapFactory.decodeFile(filePath, opts);
        if (bmp == null) return false;

        bmp = applyExifOrientation(filePath, bmp);
        target.setImageBitmap(bmp);
        return true;
    }

    private static Bitmap applyExifOrientation(String path, Bitmap bitmap) {
        try {
            ExifInterface exif = new ExifInterface(path);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int degrees = 0;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) degrees = 90;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) degrees = 180;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) degrees = 270;
            if (degrees == 0) return bitmap;

            Matrix m = new Matrix();
            m.postRotate(degrees);
            Bitmap rotated = Bitmap.createBitmap(
                    bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (Exception ignored) {
            return bitmap;
        }
    }

    /**
     * Deletes {@code file} if non-null and existing, ignoring the return value.
     *
     * @param file file to remove, or {@code null}
     */
    public static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    /**
     * Deletes all cached temporary capture files inside the session captures directory.
     *
     * @param context Android context providing the cache directory
     */
    public static void clearSessionPhotoCache(Context context) {
        File dir = new File(context.getCacheDir(), CAPTURES_DIR);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                deleteQuietly(f);
            }
        }
    }
}
