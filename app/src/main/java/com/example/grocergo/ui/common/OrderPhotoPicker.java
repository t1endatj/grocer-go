package com.example.grocergo.ui.common;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Toast;
import com.example.grocergo.ui.common.MarketViews;
import java.io.IOException;
import java.util.function.BiPredicate;

// mở máy ảnh hoặc thư viện để đính kèm ảnh liên quan đến đơn
public final class OrderPhotoPicker {
    public static final int HANDOFF=-1, COMPLAINT=-2;
    private static final int PICK_ORDER_PHOTO=31;
    private static final int TAKE_ORDER_PHOTO=32;
    private static final int READ=Intent.FLAG_GRANT_READ_URI_PERMISSION;
    private static final int CAMERA_ACCESS=READ | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    public static final class Photo {
        public final int line;
        public final String source;

        private Photo(int line,String source) {
            this.line=line;
            this.source=source;
        }
    }

    private final Activity activity;
    private final MarketViews ui;
    private int orderId, line=-1;
    private Uri cameraOutput;

    public OrderPhotoPicker(Activity activity,MarketViews ui) {
        this.activity=activity;
        this.ui=ui;
    }

    public void restoreState(Bundle state) {
        orderId=state.getInt("photoOrderId");
        line=state.getInt("photoLine",-1);
        String pendingPhoto=state.getString("cameraOutput","");
        if(!pendingPhoto.isEmpty()) cameraOutput=Uri.parse(pendingPhoto);
    }

    public void saveState(Bundle state) {
        state.putInt("photoOrderId",orderId);
        state.putInt("photoLine",line);
        if(cameraOutput!=null) state.putString("cameraOutput",cameraOutput.toString());
    }

    public void choose(int orderNumber,int lineIndex) {
        String title=lineIndex==COMPLAINT?"Ảnh khiếu nại":lineIndex==HANDOFF?"Ảnh bàn giao":"Ảnh đồng hồ cân";
        ui.pick(title,new String[]{"Chụp ảnh","Chọn ảnh trên máy"},-1,
            option -> openSource(orderNumber,lineIndex,option==0));
    }

    @SuppressWarnings("deprecation")
    private void openSource(int orderNumber,int lineIndex,boolean camera) {
        orderId=orderNumber;
        line=lineIndex;
        try {
            Intent intent=camera?cameraIntent():
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    .addFlags(READ | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            activity.startActivityForResult(intent,camera?TAKE_ORDER_PHOTO:PICK_ORDER_PHOTO);
        } catch(ActivityNotFoundException missing) {
            OrderPhotoProvider.discardPhoto(activity,takeCameraOutput());
            toast(camera?"Thiết bị chưa có ứng dụng camera.":"Thiết bị chưa có ứng dụng chọn ảnh.");
        } catch(IOException | SecurityException unavailable) {
            OrderPhotoProvider.discardPhoto(activity,takeCameraOutput());
            toast("Không mở được camera. Hãy chọn ảnh trên máy.");
        }
    }

    private Intent cameraIntent() throws IOException {
        cameraOutput=OrderPhotoProvider.createPhoto(activity);
        Intent capture=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,cameraOutput);
        capture.setClipData(ClipData.newRawUri("Ảnh đơn hàng",cameraOutput));
        return capture.addFlags(CAMERA_ACCESS);
    }

    private Uri takeCameraOutput() {
        Uri output=cameraOutput;
        cameraOutput=null;
        if(output!=null) activity.revokeUriPermission(output,CAMERA_ACCESS);
        return output;
    }

    // bỏ kết quả ảnh nếu thao tác bị hủy hoặc bước nhận ảnh đã thay đổi
    public Photo readResult(int request,int result,Intent response,BiPredicate<Integer,Integer> canAttach) {
        if(request!=PICK_ORDER_PHOTO && request!=TAKE_ORDER_PHOTO) return null;
        Uri captured=request==TAKE_ORDER_PHOTO?takeCameraOutput():null;
        if(result!=Activity.RESULT_OK || !canAttach.test(orderId,line)) {
            OrderPhotoProvider.discardPhoto(activity,captured);
            return null;
        }
        try {
            Uri photo=request==TAKE_ORDER_PHOTO?readCameraPhoto(captured):readPickedPhoto(response);
            return photo==null?null:new Photo(line,photo.toString());
        } catch(IOException | SecurityException unavailable) {
            OrderPhotoProvider.discardPhoto(activity,captured);
            toast("Không lưu được ảnh này. Hãy chọn một ảnh khác.");
            return null;
        }
    }

    private Uri readCameraPhoto(Uri photo) throws IOException {
        if(!OrderPhotoProvider.hasPhoto(activity,photo)) throw new IOException("Missing camera photo");
        return photo;
    }

    private Uri readPickedPhoto(Intent response) {
        Uri photo=response==null?null:response.getData();
        if(photo!=null) activity.getContentResolver().takePersistableUriPermission(photo,READ);
        return photo;
    }

    private void toast(String message) {
        Toast.makeText(activity,message,Toast.LENGTH_SHORT).show();
    }
}
