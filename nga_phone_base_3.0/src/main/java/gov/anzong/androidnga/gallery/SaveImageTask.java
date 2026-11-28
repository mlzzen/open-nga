package gov.anzong.androidnga.gallery;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.Target;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.reactivestreams.Subscription;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import gov.anzong.androidnga.R;
import gov.anzong.androidnga.base.util.ContextUtils;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import sp.phone.http.OnSimpleHttpCallBack;
import sp.phone.rxjava.BaseSubscriber;
import sp.phone.util.ActivityUtils;

public class SaveImageTask {

    private static final String ALBUM = "nga_open_source";

    private static final String PATH_IMAGES = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES) + "/" + ALBUM + "/";

    private Context mContext;

    private int mDownloadCount;

    private Subscription mSubscription;

    public SaveImageTask() {
        mContext = ContextUtils.getContext();
    }

    public static class DownloadResult {

        File file;

        String url;

        public DownloadResult(File file, String url) {
            this.file = file;
            this.url = url;
        }
    }

    public void execute(OnSimpleHttpCallBack<DownloadResult> callBack, String... urls) {

        if (isRunning()) {
            ActivityUtils.showToast("图片正在下载，防止风怒！！");
            return;
        }

        mDownloadCount = 0;
        Observable.fromArray(urls)
                .observeOn(Schedulers.io())
                .map(url -> {
                    File file = Glide
                            .with(mContext)
                            .load(url)
                            .downloadOnly(Target.SIZE_ORIGINAL, Target.SIZE_ORIGINAL)
                            .get();
                    return new DownloadResult(file, url);
                })
                .map(result -> {
                    String url = result.url;
                    String suffix = url.substring(url.lastIndexOf('.'));
                    int questionMarkPosition = suffix.lastIndexOf('?');
                    if (questionMarkPosition != -1) {
                        suffix = suffix.substring(0, questionMarkPosition);
                    }
                    String name = System.currentTimeMillis() + suffix;
                    return new DownloadResult(saveToGallery(result.file, name, suffix), url);
                })
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(new BaseSubscriber<DownloadResult>() {
                    @Override
                    public void onNext(DownloadResult result) {
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            Uri uri = Uri.fromFile(result.file);
                            ContextUtils.getContext().sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, uri));
                        }
                        mDownloadCount++;
                        if (mDownloadCount == urls.length) {
                            if (urls.length > 1) {
                                ActivityUtils.showToast("所有图片已保存");
                            } else {
                                ActivityUtils.showToast(mContext.getString(R.string.file_saved) + result.file.getAbsolutePath());
                            }
                        }
                        callBack.onResult(result);
                    }

                    @Override
                    public void onComplete() {
                        mSubscription = null;
                    }

                    @Override
                    public void onSubscribe(Subscription subscription) {
                        super.onSubscribe(subscription);
                        mSubscription = subscription;
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        mSubscription = null;
                        ActivityUtils.showToast("下载失败");
                    }

                });
    }

    /**
     * Android 10 起公共 Pictures 目录不能用 File 直写，改为写入 MediaStore 相册。
     */
    private File saveToGallery(File cacheFile, String name, String suffix) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, guessMimeType(suffix));
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + ALBUM);
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri uri = mContext.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new IOException("MediaStore insert failed");
            }
            try (OutputStream os = mContext.getContentResolver().openOutputStream(uri)) {
                if (os == null) {
                    throw new IOException("openOutputStream failed");
                }
                try (InputStream is = new FileInputStream(cacheFile)) {
                    IOUtils.copy(is, os);
                }
            } catch (IOException e) {
                mContext.getContentResolver().delete(uri, null, null);
                throw e;
            }
            values.clear();
            values.put(MediaStore.Images.Media.IS_PENDING, 0);
            mContext.getContentResolver().update(uri, values, null, null);
            return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    ALBUM + "/" + name);
        }
        File dir = new File(PATH_IMAGES);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("mkdirs failed: " + dir);
        }
        File target = new File(dir, name);
        FileUtils.copyFile(cacheFile, target);
        return target;
    }

    private String guessMimeType(String suffix) {
        String s = suffix == null ? "" : suffix.toLowerCase();
        if (s.endsWith(".png")) {
            return "image/png";
        } else if (s.endsWith(".gif")) {
            return "image/gif";
        } else if (s.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    private boolean isRunning() {
        return mSubscription != null;
    }
}
