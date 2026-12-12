package com.workbalance.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;

public final class MainActivity extends Activity {
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        showRoles();
    }

    private void showRoles() {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(28, 48, 28, 28);
        page.setBackgroundColor(getColor(R.color.wb_surface));

        TextView title = label("Choose your role", 28, R.color.wb_navy);
        page.addView(title);
        TextView welcome = new TextView(this);
        welcome.setText("WorkBalance brings your team together.");
        welcome.setTextColor(getColor(R.color.muted));
        welcome.setPadding(0, 8, 0, 24);
        page.addView(welcome);

        for (String role : new String[] {"HR", "Manager", "Finance", "Employee"}) {
            Button button = new Button(this);
            button.setText(role);
            button.setTextColor(Color.WHITE);
            button.setBackgroundTintList(getColorStateList(R.color.wb_teal));
            button.setOnClickListener(v -> showRole(role));
            page.addView(button, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 56));
        }
        setContentView(page);
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(getColor(color));
        return view;
    }

    private void showRole(String role) {
        page.removeAllViews();
        page.addView(label(role + " workspace", 26, R.color.wb_navy));
        page.addView(label("Role selected", 16, R.color.muted));
        Button back = new Button(this);
        back.setText("Choose another role");
        back.setOnClickListener(v -> showRoles());
        page.addView(back);
    }
}
