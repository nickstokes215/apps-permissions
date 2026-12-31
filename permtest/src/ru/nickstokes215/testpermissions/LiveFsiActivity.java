package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Полноэкранный интент. Если право есть, открывается даже на погашенном экране. */
public final class LiveFsiActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xFF101410);
        box.setPadding(48, 48, 48, 48);
        TextView title = new TextView(this);
        title.setText(Tr.t("Полноэкранный интент открылся"));
        title.setTextColor(0xFF7DCEA0);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        TextView body = new TextView(this);
        body.setText(Tr.t("Экран зажёгся из уведомления. Если вместо этого была только шторка, право USE_FULL_SCREEN_INTENT не выдано или система его урезала."));
        body.setTextColor(0xFFB5B5B5);
        body.setTextSize(16);
        body.setPadding(0, 24, 0, 24);
        box.addView(body);
        Button close = new Button(this);
        close.setText(Tr.t("Закрыть"));
        close.setOnClickListener(v -> finish());
        box.addView(close);
        setContentView(box);
        LiveLab.report("Окно полного экрана открылось.");
    }
}
