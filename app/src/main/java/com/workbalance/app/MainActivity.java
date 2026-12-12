package com.workbalance.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout page = new LinearLayout(this);
        page.setGravity(Gravity.CENTER);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(32, 32, 32, 32);
        page.setBackgroundColor(Color.rgb(245, 248, 250));

        TextView logo = new TextView(this);
        logo.setText("WB");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(28);
        logo.setGravity(Gravity.CENTER);
        logo.setBackgroundColor(Color.rgb(20, 66, 78));
        page.addView(logo, new LinearLayout.LayoutParams(96, 96));

        TextView title = new TextView(this);
        title.setText("WorkBalance");
        title.setTextColor(Color.rgb(20, 66, 78));
        title.setTextSize(32);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 24, 0, 8);
        page.addView(title);

        TextView welcome = new TextView(this);
        welcome.setText("A better balance at work");
        welcome.setTextColor(Color.DKGRAY);
        welcome.setTextSize(16);
        welcome.setGravity(Gravity.CENTER);
        page.addView(welcome);

        setContentView(page);
    }
}
