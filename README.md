# WorkBalance for Android · 13.0

Open the extracted WorkBalance folder containing settings.gradle in Android Studio. Use Gradle JDK 17, Android SDK platform 34 and Android SDK Build Tools 34.0.0. Allow internet access for the first Gradle sync and test dependency downloads. Run the app on Android 7.0 or later. The installed app works offline.

On Windows run BUILD_DEBUG.bat to build, or run gradlew.bat :app:assembleDebug :app:testDebugUnitTest to include tests. On macOS or Linux use ./gradlew :app:assembleDebug :app:testDebugUnitTest. The APK is in app/build/outputs/apk/debug.

## Existing installations and local storage

The app uses one private SQLite database, workbalance.db. On the emulator this lives in the virtual device's data on your computer. On a phone it lives on the phone. It does not sync with the website. The bundled database is only a starting point. Editing a project copy will not update an installed database.

For an existing installation, build with the same signing key as before, usually by using the same Android Studio account on the same computer. The supplied debug APK uses a different machine's key. If Android rejects the signature, use a new emulator for the supplied APK. Keep the existing installation and avoid Clear storage, Wipe Data and uninstalling if you need its records.

For a backup, sign in as HR and choose Export database. Choose Downloads in the Android file picker. In Android Studio open Device Explorer, navigate to /sdcard/Download and save the exported .db file to a private PC folder. This file includes account and payroll data. Export is a snapshot, not a live connection.

On first launch the app validates the bundled database, adjusts initial dates, and upgrades the schema to 7. It also handles a blank SQLite header left after interrupted initialization. Existing populated databases take precedence. If the error repeats, keep the original files and collect the WorkBalance exception from Logcat. A damaged database may require separate recovery.

## First sign-in

These are classroom records. All starting passwords are demo123. Use fictional data only.

| Role | Email |
| --- | --- |
| HR Administrator | hr@workbalance.local |
| Department Manager | manager@workbalance.local |
| Finance Manager | finance@workbalance.local |
| Employee · Mariam | employee@workbalance.local |
| Employee · Bilal | e03@workbalance.local |
| Employee · Usman | e11@workbalance.local |
| Employee · Hira | e12@workbalance.local |

## Present the team assignment

1. Sign in as Department Manager and open Recommendations. Compare candidates for Ayesha Raza's CR-101.
2. Review the 75% skill threshold and weekly capacity. The normal week is 40 hours and temporary coverage allows up to 45. A matching employee with 36 hours can accept 7 more. Ali has no remaining hours.
3. Choose your own coverage team. Enter 6 hours for Usman and 2 for Hira. Review the team, select the primary replacement, enter handover notes and request team consent.
4. Sign in as each employee in turn. Open My duties and accept. Return to the manager's Recommendations and approve the assignment. Both employees reach 45 hours.
5. This saves the assignment. Use a separate fresh virtual device if you need the original scenario again. Custom selection applies to a shared skill set. Multiple task groups use automatic splitting.

## Project map

The app uses one MainActivity with separate Java classes and XML layouts for each screen. The website's role colors and dashboard sections are adapted to phone screens. The Android project keeps the newer 25-person roster and custom team workflow.

| Layout in app/src/main/res/layout | Controller |
| --- | --- |
| activity_main.xml | MainActivity.java |
| activity_role_selection.xml | RoleSelection.java |
| activity_hr.xml | HrDashboard.java |
| activity_dept_manager.xml | DepartmentManagerDashboard.java |
| activity_finance_manager.xml | FinanceManagerDashboard.java |
| activity_employee.xml | EmployeeDashboard.java |

RoleNavigation handles the bottom tabs. EmployeeAdapter binds RecyclerView rows. LinearLayout and ScrollView support the dashboards and forms. The Android document picker handles the export intent. Shared values are in res/values and graphics in res/drawable. Coverage, Planner, Duties and Finance implement the workflows. The screenshots folder shows the role chooser and four dashboards rendered by Robolectric.
