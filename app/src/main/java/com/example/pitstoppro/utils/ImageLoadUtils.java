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

    public static File getCapturesDir(Context context) {
        return ensureSubDir(context.getCacheDir(), CAPTURES_DIR);
    }

    public static File getVehiclePhotosDir(Context context) {
        return ensureSubDir(context.getFilesDir(), VEHICLE_PHOTOS_DIR);
    }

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

    public static void deleteFileByPath(String path) {
        if (path == null || path.trim().isEmpty()) return;
        deleteQuietly(new File(path));
    }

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

    public static File createTempCameraFile(Context context, String prefix) throws IOException {
        return File.createTempFile(prefix + "_", ".jpg", getCapturesDir(context));
    }

    public static Uri getUriForFile(Context context, File file) {
        return FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                file);
    }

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

    public static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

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
