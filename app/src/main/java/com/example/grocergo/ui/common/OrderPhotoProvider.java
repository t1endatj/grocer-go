package com.example.grocergo.ui.common;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;

// cấp đường dẫn tạm để máy ảnh ghi vào vùng lưu trữ của ứng dụng
public final class OrderPhotoProvider extends ContentProvider {
    private static final String DIRECTORY="order-photos";

    public static Uri createPhoto(Context context) throws IOException {
        File folder=new File(context.getFilesDir(),DIRECTORY);
        if(!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot create photo directory");
        File photo=new File(folder,UUID.randomUUID()+".jpg");
        if(!photo.createNewFile()) throw new IOException("Cannot create photo");
        return new Uri.Builder().scheme("content").authority(context.getPackageName()+".orderphotos")
            .appendPath(photo.getName()).build();
    }

    public static boolean hasPhoto(Context context,Uri uri) {
        File photo=photoFile(context,uri);
        return photo!=null && photo.length()>0;
    }

    public static void discardPhoto(Context context,Uri uri) {
        File photo=photoFile(context,uri);
        if(photo!=null) photo.delete();
    }

    // chỉ nhận đường dẫn ảnh thuộc thư mục lưu ảnh của ứng dụng
    private static File photoFile(Context context,Uri uri) {
        if(uri==null || !"content".equals(uri.getScheme()) || uri.getPathSegments().size()!=1 ||
                !(context.getPackageName()+".orderphotos").equals(uri.getAuthority())) return null;
        String name=uri.getLastPathSegment();
        if(name==null || !name.matches("[0-9a-f-]{36}\\.jpg")) return null;
        return new File(new File(context.getFilesDir(),DIRECTORY),name);
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) { return photoFile(getContext(),uri)==null?null:"image/jpeg"; }

    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        File photo=photoFile(getContext(),uri);
        if(photo==null || !photo.isFile()) throw new FileNotFoundException("Unknown order photo");
        return ParcelFileDescriptor.open(photo,ParcelFileDescriptor.parseMode(mode));
    }

    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sortOrder) {
        File photo=photoFile(getContext(),uri);
        if(photo==null || !photo.isFile()) return null;
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor result=new MatrixCursor(columns,1);
        Object[] values=new Object[columns.length];
        for(int i=0;i<columns.length;i++) {
            if(OpenableColumns.DISPLAY_NAME.equals(columns[i])) values[i]=photo.getName();
            else if(OpenableColumns.SIZE.equals(columns[i])) values[i]=photo.length();
        }
        result.addRow(values);
        return result;
    }

    @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
}
