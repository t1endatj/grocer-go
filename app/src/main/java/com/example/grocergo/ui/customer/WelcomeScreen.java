package com.example.grocergo.ui.customer;

import android.view.View;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import com.example.grocergo.R;
import static com.example.grocergo.ui.common.MarketViews.get;

// đổi nội dung ba trang giới thiệu trong cùng một bố cục
public final class WelcomeScreen {
    private static final String[] TITLES={
        "Tươi từ chợ, giao tận bếp",
        "Nhập khối lượng, ghi chú theo ý bạn",
        "Người đi chợ hộ chọn món tươi cho bạn"
    };
    private static final String[] DESCRIPTIONS={
        "Chọn rau củ, thịt cá và đồ khô từ các sạp giao tới địa chỉ của bạn.",
        "Chọn số gram hoặc kilôgam bạn cần, rồi ghi chú riêng cho từng món.",
        "Theo dõi đơn và xem ảnh cân hàng sau khi sạp chuẩn bị xong."
    };
    private static final int[] IMAGES={
        R.drawable.onboarding_market,R.drawable.market_banner,R.drawable.onboarding_fresh_food
    };
    private static final int[] DOTS={R.id.intro_dot_one,R.id.intro_dot_two,R.id.intro_dot_three};
    private int page;

    public int page() { return page; }

    public void setPage(int index) { page=Math.max(0,Math.min(index,TITLES.length-1)); }

    public boolean back(View intro,boolean replay) {
        if(page==0) return false;
        page--;
        bindPage(intro,replay,true);
        return true;
    }

    public void show(View intro,boolean replay,Runnable finish) {
        bindPage(intro,replay,false);
        get(intro,R.id.intro_skip).setOnClickListener(v -> finish.run());
        get(intro,R.id.intro_continue).setOnClickListener(v -> {
            if(page==TITLES.length-1) finish.run();
            else {
                page++;
                bindPage(intro,replay,true);
            }
        });
    }

    private void bindPage(View intro,boolean replay,boolean animate) {
        TextView title=get(intro,R.id.intro_title);
        ImageView image=get(intro,R.id.intro_image);
        title.setText(TITLES[page]);
        ((TextView)get(intro,R.id.intro_description)).setText(DESCRIPTIONS[page]);
        image.setImageResource(IMAGES[page]);
        ((TextView)get(intro,R.id.intro_continue)).setText(page<TITLES.length-1?"Tiếp tục":
            replay?"Quay lại tài khoản":"Bắt đầu");
        for(int i=0;i<DOTS.length;i++) {
            View dot=get(intro,DOTS[i]);
            dot.setSelected(i==page);
            dot.getLayoutParams().width=Math.round((i==page?20:8)*dot.getResources().getDisplayMetrics().density);
            dot.requestLayout();
        }
        get(intro,R.id.intro_dots).setContentDescription("Trang "+(page+1)+" trên "+DOTS.length);
        if(!animate) return;
        ((ScrollView)intro).scrollTo(0,0);
        View copy=get(intro,R.id.intro_copy);
        copy.animate().cancel();
        image.animate().cancel();
        copy.setAlpha(.65f);
        image.setAlpha(.55f);
        copy.animate().alpha(1f).setDuration(180L).start();
        image.animate().alpha(1f).setDuration(220L).start();
    }
}
