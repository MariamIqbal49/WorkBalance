package com.workbalance.app;

import android.view.View;

final class RoleSelection {
    private final MainActivity ui;

    RoleSelection(MainActivity ui) {
        this.ui = ui;
    }

    void show() {
        ui.findViewById(R.id.title).setVisibility(View.GONE);
        View roles = ui.add(R.layout.activity_role_selection);
        bind(roles, R.id.role_hr, "HR");
        bind(roles, R.id.role_manager, "Manager");
        bind(roles, R.id.role_finance, "Finance");
        bind(roles, R.id.role_employee, "Employee");
    }

    private void bind(View roles, int id, String role) {
        roles.findViewById(id).setOnClickListener(v -> ui.navigate(() -> ui.signIn(role)));
    }
}
