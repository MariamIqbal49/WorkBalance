package com.workbalance.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;

public final class MainActivity extends Activity {
    private LinearLayout page;
    private Database database;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        database = new Database(this);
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
        welcome.setText("WorkBalance brings your team together.\n"
                + database.employeeCount() + " demo employees in SQLite");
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
        page.setPadding(24, 40, 24, 24);
        TextView header = label(role + " dashboard", 26, R.color.wb_navy);
        page.addView(header);
        page.addView(label("Welcome to your WorkBalance overview", 15, R.color.muted));

        String first = role.equals("Employee") ? "My shifts" : "Team overview";
        String second = role.equals("Finance") ? "Monthly payroll" : "Upcoming work";
        addCard(first, role.equals("HR") ? "25 active team members" : "Your people and workload");
        addCard(second, role.equals("Manager") ? "3 coverage requests" : "Plans and updates at a glance");

        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        for (String tab : new String[] {"Home", "Schedule", "Team", "Profile"}) {
            Button item = new Button(this);
            item.setText(tab);
            item.setTextSize(12);
            item.setOnClickListener(v -> header.setText(role + " · " + tab));
            navigation.addView(item, new LinearLayout.LayoutParams(0, 52, 1));
        }
        page.addView(navigation);

        Button back = new Button(this);
        back.setText("Switch role");
        back.setOnClickListener(v -> showRoles());
        page.addView(back);
        setContentView(page);
    }

    @Override
    protected void onDestroy() {
        if (database != null) database.close();
        super.onDestroy();
    }

    private void addCard(String title, String detail) {
        TextView card = label(title + "\n" + detail, 18, R.color.wb_navy);
        card.setBackgroundColor(Color.WHITE);
        card.setPadding(18, 24, 18, 24);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 18, 0, 0);
        page.addView(card, params);
    }
}
