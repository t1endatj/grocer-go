package com.example.grocergo.ui.customer;

import android.animation.ValueAnimator;
import android.graphics.drawable.Animatable;
import android.os.Build;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.ImageView;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import java.util.function.Function;
import static com.example.grocergo.ui.common.MarketViews.get;

// hiển thị màn giới thiệu và hiệu ứng xe đẩy chạy vào hoặc ra khi chuyển màn
public final class WelcomeScreen {
    private final MarketViews ui;

    public WelcomeScreen(MarketViews ui) { this.ui=ui; }

    public void show(View intro,boolean returnToAccount,Function<View,View> finish) {
        Button continueButton=get(intro,R.id.intro_continue);
        if(returnToAccount) {
            continueButton.setText("Quay lại tài khoản");
            continueButton.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,0,0);
        }
        continueButton.setOnClickListener(button -> leaveIntro(intro,button,finish));
        if(!introMotionEnabled()) return;

        View copy=get(intro,R.id.intro_copy);
        copy.setAlpha(.65f);
        copy.setTranslationY(ui.dp(8));
        copy.animate().alpha(1f).translationY(0f).setDuration(250L).start();
        playIntroCart(intro);
    }

    private void playIntroCart(View intro) {
        View art=get(intro,R.id.intro_art);
        View moving=get(art,R.id.intro_cart_motion);
        moving.setAlpha(0f);
        moving.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view,int left,int top,int right,int bottom,
                    int oldLeft,int oldTop,int oldRight,int oldBottom) {
                view.removeOnLayoutChangeListener(this);
                float entry=-(art.getMeasuredWidth()+view.getWidth())/2f-ui.dp(22);
                view.setTranslationX(entry);
                view.setAlpha(1f);
                playCartEffects(view);
                view.animate().translationX(0f)
                    .setInterpolator(AnimationUtils.loadInterpolator(art.getContext(),R.interpolator.intro_cart_ease))
                    .setDuration(art.getResources().getInteger(R.integer.intro_cart_duration)).start();
            }
        });
    }

    // chạy xe ra khỏi màn và khóa nút trong lúc chuyển giao diện
    private void leaveIntro(View intro,View button,Function<View,View> finish) {
        View art=get(intro,R.id.intro_art);
        View moving=get(art,R.id.intro_cart_motion);
        if(!introMotionEnabled() || !moving.isLaidOut()) {
            finish.apply(intro);
            return;
        }

        button.setEnabled(false);
        View copy=get(intro,R.id.intro_copy);
        copy.animate().cancel();
        copy.animate().alpha(.25f).setDuration(320L).start();
        button.animate().alpha(.6f).setDuration(320L).start();
        moving.animate().cancel();
        playCartEffects(moving);
        float exit=(art.getWidth()+moving.getWidth())/2f+ui.dp(22);
        moving.animate().translationX(exit).setInterpolator(new AccelerateInterpolator())
            .setDuration(420L).withEndAction(() -> finishIntroTransition(intro,finish)).start();
    }

    private void finishIntroTransition(View intro,Function<View,View> finish) {
        if(!intro.isAttachedToWindow()) return;
        View destination=finish.apply(intro);
        if(destination==null) return;
        destination.setAlpha(.75f);
        destination.animate().alpha(1f).setDuration(160L).start();
    }

    private void playCartEffects(View moving) {
        View wind=get(moving,R.id.intro_wind);
        wind.animate().cancel();
        wind.setTranslationX(0f);
        wind.setAlpha(.7f);
        wind.animate().alpha(0f).translationX(-ui.dp(10)).setStartDelay(65L).setDuration(450L).start();
        ImageView cart=get(moving,R.id.intro_cart);
        if(cart.getDrawable() instanceof Animatable) {
            Animatable wheels=(Animatable)cart.getDrawable();
            if(!wheels.isRunning()) wheels.start();
        }
    }

    private boolean introMotionEnabled() {
        return Build.VERSION.SDK_INT<26 || ValueAnimator.areAnimatorsEnabled();
    }
}
