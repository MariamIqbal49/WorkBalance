package com.workbalance.app;

import android.view.View;
import android.widget.Button;
import android.widget.PopupMenu;

final class RoleNavigation {
    private final MainActivity ui;

    RoleNavigation(MainActivity ui) {
        this.ui = ui;
    }

    void home() {
        Dashboard dashboard =
                switch (ui.role) {
                    case "HR" -> new HrDashboard(ui);
                    case "Manager" -> new DepartmentManagerDashboard(ui);
                    case "Finance" -> new FinanceManagerDashboard(ui);
                    case "Employee" -> new EmployeeDashboard(ui);
                    default -> throw new IllegalStateException("Sign in first");
                };
        dashboard.render();
    }

    void tabs(String title) {
        ui.findViewById(R.id.tabs).setVisibility(View.VISIBLE);
        tab(R.id.tab_home, "Home", R.drawable.ic_home, ui::home, title.equals("Overview"));
        switch (ui.role) {
            case "HR":
                tab(
                        R.id.tab_first,
                        "People",
                        R.drawable.ic_people,
                        ui.coverage::directory,
                        title.equals("Employee directory"));
                tab(
                        R.id.tab_second,
                        "Coverage",
                        R.drawable.ic_plan,
                        ui.coverage::requests,
                        title.equals("Coverage requests"));
                break;
            case "Manager":
                tab(
                        R.id.tab_first,
                        "Match",
                        R.drawable.ic_match,
                        ui.coverage::requests,
                        title.equals("Recommendations"));
                tab(
                        R.id.tab_second,
                        "Hours",
                        R.drawable.ic_clock,
                        ui.duties::hours,
                        title.equals("Overtime approvals"));
                break;
            case "Finance":
                tab(
                        R.id.tab_first,
                        "Payroll",
                        R.drawable.ic_wallet,
                        ui.finance::payroll,
                        title.equals("Payroll review"));
                tab(
                        R.id.tab_second,
                        "Payslips",
                        R.drawable.ic_file,
                        ui.finance::slips,
                        title.equals("Published payslips"));
                break;
            case "Employee":
                tab(
                        R.id.tab_first,
                        "Duties",
                        R.drawable.ic_plan,
                        ui.duties::list,
                        title.equals("My duties"));
                tab(
                        R.id.tab_second,
                        "Hours",
                        R.drawable.ic_clock,
                        ui.duties::hours,
                        title.equals("My additional hours"));
                break;
        }
        ui.findViewById(R.id.tab_more).setOnClickListener(this::more);
    }

    private void tab(int id, String label, int icon, Runnable destination, boolean current) {
        Button b = ui.findViewById(id);
        b.setText(label);
        b.setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0);
        b.setBackgroundResource(current ? R.color.secondary_surface : R.color.wb_white);
        b.setSelected(current);
        b.setOnClickListener(
                v -> {
                    ui.history.clear();
                    if (id != R.id.tab_home) ui.history.push(ui::home);
                    ui.page = destination;
                    ui.safe(destination);
                });
    }

    private void more(View source) {
        PopupMenu menu = new PopupMenu(ui, source);
        item(menu, "Search workspace", new WorkspaceSearch(ui)::show);
        if (ui.is("HR")) item(menu, "Workforce analytics", ui.coverage::analytics);
        if (ui.is("HR") || ui.is("Manager")) item(menu, "Assignments & handover", ui.duties::list);
        if (!ui.is("Finance"))
            item(menu, "Coverage calendar", () -> ui.calendarPage(Dates.month(Dates.today())));
        if (ui.is("Employee")) item(menu, "My payslips", ui.finance::slips);
        item(menu, ui.is("Finance") ? "Salary corrections" : "Concerns", ui.finance::concerns);
        menu.getMenu()
                .add(0, 9001, 0, "Sign out")
                .setOnMenuItemClickListener(
                        x -> {
                            ui.login();
                            return true;
                        });
        menu.show();
    }

    private void item(PopupMenu menu, String label, Runnable destination) {
        menu.getMenu()
                .add(label)
                .setOnMenuItemClickListener(
                        x -> {
                            ui.navigate(destination);
                            return true;
                        });
    }
}
