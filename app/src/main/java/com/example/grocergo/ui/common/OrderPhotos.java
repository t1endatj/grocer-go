package com.example.grocergo.ui.common;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import static com.example.grocergo.ui.common.MarketViews.get;

// đọc và hiển thị ảnh đơn hàng ở luồng nền để giao diện vẫn phản hồi
public final class OrderPhotos {
    private static final int PREVIEW_SIZE=768;
    private static final ExecutorService PREVIEWS=Executors.newFixedThreadPool(2);

    private OrderPhotos() {}

    public static void show(MarketViews ui,LinearLayout target,String source,String label) {
        show(ui,target,source,label,readable -> {});
    }

    public static void show(MarketViews ui,LinearLayout target,String source,String label,Consumer<Boolean> onRead) {
        if(source.isEmpty()) return;
        View preview=ui.inflate(R.layout.view_order_photo,target);
        ImageView image=get(preview,R.id.photo);
        TextView status=get(preview,R.id.note);
        image.setContentDescription(label);
        ui.append(target,preview,8);
        Context context=target.getContext().getApplicationContext();
        PREVIEWS.execute(() -> {
            Bitmap bitmap=readPreview(context,Uri.parse(source));
            preview.post(() -> {
                if(bitmap==null) {
                    status.setText("Ảnh đã đính kèm hiện không mở được.");
                } else {
                    status.setVisibility(View.GONE);
                    image.setImageBitmap(bitmap);
                    image.setVisibility(View.VISIBLE);
                }
                onRead.accept(bitmap!=null);
            });
        });
    }

    private static Bitmap readPreview(Context context,Uri uri) {
        try {
            return thumbnail(context,uri);
        } catch(IOException | RuntimeException unavailable) {
            return null;
        }
    }

    // giảm kích thước giải mã ảnh xem trước để hạn chế dùng bộ nhớ
    private static Bitmap thumbnail(Context context,Uri uri) throws IOException {
        if(Build.VERSION.SDK_INT>=28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(),uri),
                (decoder,info,source) -> decoder.setTargetSampleSize(sampleSize(info.getSize().getWidth(),info.getSize().getHeight())));
        }
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        try(InputStream input=context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(input,null,options);
        }
        options.inJustDecodeBounds=false;
        options.inSampleSize=sampleSize(options.outWidth,options.outHeight);
        try(InputStream input=context.getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(input,null,options);
        }
    }

    private static int sampleSize(int width,int height) {
        int size=1;
        for(int longest=Math.max(width,height);longest>PREVIEW_SIZE;longest/=2) size*=2;
        return size;
    }
}
