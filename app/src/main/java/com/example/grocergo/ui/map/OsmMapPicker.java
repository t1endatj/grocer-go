package com.example.grocergo.ui.map;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.http.HttpResponseCache;
import android.view.MotionEvent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.example.grocergo.model.MarketData.GeoPoint;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.Consumer;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;

// cho ghim tọa độ trên bản đồ khu vực mẫu hoặc chọn điểm có sẵn
public final class OsmMapPicker {
    private static final int ZOOM=14, TILE=256, LEFT_TILE=13049, TOP_TILE=7697, TOP_CROP=45, HEIGHT=280;
    private static final double WORLD=1<<ZOOM;
    private static final GeoPoint[] POINTS={THAO_DIEN,AN_KHANH,BINH_AN};
    private static final String[] LABELS={"Thảo Điền","An Khánh","Bình An"};

    private OsmMapPicker() {}

    public static void show(MarketViews ui,LinearLayout parent,GeoPoint initial,Consumer<GeoPoint> use) {
        LinearLayout panel=(LinearLayout)ui.inflate(R.layout.view_location_picker,parent);
        ImageView map=get(panel,R.id.location_map);
        GeoPoint[] point={initial==null?THAO_DIEN:initial};
        Bitmap[] base={null};
        Runnable update=() -> {
            if(base[0]!=null) map.setImageBitmap(withMarker(base[0],point[0]));
            text(panel,R.id.location_hint,(base[0]==null?"":"Chạm bản đồ để ghim · © OpenStreetMap contributors\n")
                +"Tọa độ "+point[0].label());
        };
        ui.choices(panel,LABELS,-1,index -> { point[0]=POINTS[index]; update.run(); });
        AlertDialog dialog=new AlertDialog.Builder(parent.getContext()).setTitle("Chọn vị trí")
            .setView(panel).setNegativeButton("Hủy",null)
            .setPositiveButton("Chọn vị trí",(d,w) -> use.accept(point[0])).show();
        // quy đổi vị trí chạm trên ảnh bản đồ thành vĩ độ và kinh độ
        map.setOnTouchListener((view,event) -> {
            if(base[0]==null) return false;
            if(event.getAction()==MotionEvent.ACTION_UP) {
                double x=LEFT_TILE+Math.max(0,Math.min(1,event.getX()/map.getWidth()));
                double y=TOP_TILE+(TOP_CROP+HEIGHT*Math.max(0,Math.min(1,event.getY()/map.getHeight())))/TILE;
                point[0]=new GeoPoint(Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*y/WORLD)))),x/WORLD*360-180);
                update.run();
                view.performClick();
            }
            return true;
        });
        File cache=new File(parent.getContext().getCacheDir(),"osm-http");
        new Thread(() -> {
            Bitmap tiles=load(cache);
            map.post(() -> {
                if(!dialog.isShowing()) return;
                base[0]=tiles;
                if(tiles==null) text(panel,R.id.location_hint,"Bản đồ chưa tải được. Chọn một vị trí mẫu bên dưới.");
                else update.run();
            });
        },"grocergo-map").start();
    }

    // ghép hai ô bản đồ và dùng bộ nhớ đệm cho lần mở sau
    private static Bitmap load(File cache) {
        try {
            if(HttpResponseCache.getInstalled()==null) HttpResponseCache.install(cache,2*1024*1024);
            Bitmap north=tile(TOP_TILE), south=tile(TOP_TILE+1);
            if(north==null || south==null) return null;
            Bitmap result=Bitmap.createBitmap(TILE,HEIGHT,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(result);
            canvas.drawBitmap(north,0,-TOP_CROP,null);
            canvas.drawBitmap(south,0,TILE-TOP_CROP,null);
            HttpResponseCache installed=HttpResponseCache.getInstalled();
            if(installed!=null) installed.flush();
            return result;
        } catch(IOException error) {
            return null;
        }
    }

    private static Bitmap tile(int row) throws IOException {
        String url="https://tile.openstreetmap.org/"+ZOOM+"/"+LEFT_TILE+"/"+row+".png";
        HttpURLConnection request=(HttpURLConnection)new URL(url).openConnection();
        request.setRequestProperty("User-Agent","GrocerGo-Android/1.0 (+https://github.com/t1endatj/grocer-go)");
        request.setConnectTimeout(4000);
        request.setReadTimeout(4000);
        try(InputStream stream=request.getInputStream()) {
            return BitmapFactory.decodeStream(stream);
        } finally {
            request.disconnect();
        }
    }

    private static Bitmap withMarker(Bitmap base,GeoPoint point) {
        Bitmap result=base.copy(Bitmap.Config.ARGB_8888,true);
        double lat=Math.toRadians(point.lat);
        double mercator=Math.log(Math.tan(lat)+1/Math.cos(lat));
        float x=(float)(((point.lon+180)/360*WORLD-LEFT_TILE)*TILE);
        float y=(float)(((1-mercator/Math.PI)/2*WORLD-TOP_TILE)*TILE-TOP_CROP);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Canvas marker=new Canvas(result);
        paint.setColor(Color.WHITE);
        marker.drawCircle(x,y,8,paint);
        paint.setColor(0xff245537);
        marker.drawCircle(x,y,5,paint);
        return result;
    }
}
