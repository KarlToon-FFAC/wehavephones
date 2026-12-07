package com.wehavephones.mobile;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.wehavephones.R;
import com.wehavephones.BuildConfig;
import com.wehavephones.MainActivity;
import com.wehavephones.XServerDisplayActivity;
import com.wehavephones.container.Container;
import com.wehavephones.container.ContainerManager;
import com.wehavephones.mobile.updates.AppUpdates;

import java.util.ArrayList;
import java.util.Comparator;

/** Persistent container and runtime controls; installation is a separate first-run screen. */
public class SetupFragment extends Fragment {
    private WeHavePhonesActivity activity;
    private Spinner containerSpinner, profileSpinner;
    private TextView profileDescription;
    private View importButton, cancelImportButton, manageContainers, sharedButton, detachSharedButton, registerSharedButton;
    private TextView sharedStatus;
    private TextView importStatus;
    private ProgressBar importProgress;
    private boolean hasContainers;
    private final Handler importHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshImport = new Runnable() {
        @Override public void run() {
            if (!isAdded() || getView() == null) return;
            renderImport();
            importHandler.postDelayed(this, 500);
        }
    };
    private WeHavePhonesRuntimeProfiles profiles;
    private ArrayList<WeHavePhonesRuntimeProfiles.Profile> profileList = new ArrayList<>();

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_wehavephones_setup, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activity = (WeHavePhonesActivity)getActivity();
        AppUpdates updates = AppUpdates.get(activity);
        ((TextView)view.findViewById(R.id.TVAppUpdateVersion)).setText(getString(R.string.wehavephones_update_version, BuildConfig.VERSION_NAME));
        ((TextView)view.findViewById(R.id.TVAppUpdateHint)).setText(updates.isSupported()
                ? R.string.wehavephones_update_card_hint : R.string.wehavephones_update_card_dev);
        CheckBox automaticUpdates = view.findViewById(R.id.CBAutomaticAppUpdates);
        automaticUpdates.setChecked(updates.isSupported() && updates.isAutomatic());
        automaticUpdates.setEnabled(updates.isSupported());
        automaticUpdates.setOnCheckedChangeListener((button, checked) -> updates.setAutomatic(checked));
        view.findViewById(R.id.BTCheckAppUpdates).setOnClickListener(v -> activity.checkForAppUpdates());
        containerSpinner = view.findViewById(R.id.SPActiveContainer);
        manageContainers = view.findViewById(R.id.BTManageContainers);
        manageContainers.setOnClickListener(v -> {
            Intent intent = new Intent(activity, MainActivity.class);
            intent.putExtra("selected_menu_item_id", R.id.main_menu_containers);
            startActivity(intent);
        });
        view.findViewById(R.id.BTNewContainer).setOnClickListener(v -> {
            if (WowImportService.isRunning()) {
                Toast.makeText(activity, R.string.wehavephones_import_wait, Toast.LENGTH_LONG).show();
                return;
            }
            activity.showSection(FirstRunSetupFragment.forNewContainer());
        });
        importButton = view.findViewById(R.id.BTImportWow);
        sharedButton = view.findViewById(R.id.BTSharedWow);
        detachSharedButton = view.findViewById(R.id.BTDetachSharedWow);
        sharedStatus = view.findViewById(R.id.TVSharedWowStatus);
        registerSharedButton = view.findViewById(R.id.BTRegisterSharedWow);
        registerSharedButton.setOnClickListener(v -> {
            if (sharedBusy()) { Toast.makeText(activity, "请先退出战网及游戏", Toast.LENGTH_LONG).show(); return; }
            new androidx.appcompat.app.AlertDialog.Builder(activity)
                    .setTitle("登记已有国服游戏")
                    .setMessage("通过官方 Agent 登记 W:，不调用安装接口。Agent 或战网仍可能自行校验或更新共享文件，若提示下载请取消。")
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("登记", (dialog, which) -> {
                        String error = BattleNetAgentJobs.start(activity, new BattleNetAgentJobs.Job(
                                BattleNetAgentJobs.Action.REGISTER_SHARED, "wowf", "wowf",
                                "魔兽无限", "W", 0xFF0D315A, "_forever_"));
                        if (error != null) Toast.makeText(activity, error, Toast.LENGTH_LONG).show();
                    }).show();
        });
        sharedButton.setOnClickListener(v -> activity.withStoragePermissions(this::chooseShared));
        detachSharedButton.setOnClickListener(v -> {
            if (sharedBusy()) { Toast.makeText(activity, "请先退出战网及游戏", Toast.LENGTH_LONG).show(); return; }
            SharedWowInstall.detach(WeHavePhonesContainers.resolve(activity));
            renderImport();
        });
        cancelImportButton = view.findViewById(R.id.BTCancelWowImport);
        importStatus = view.findViewById(R.id.TVImportWowStatus);
        importProgress = view.findViewById(R.id.PBImportWow);
        importButton.setOnClickListener(v -> activity.withStoragePermissions(() -> {
            WowImportService.start(activity.getApplicationContext(), WeHavePhonesContainers.resolve(activity));
            if (getView() != null) renderImport();
        }));
        cancelImportButton.setOnClickListener(v -> {
            WowImportService.cancel();
            cancelImportButton.setEnabled(false);
        });
        profileSpinner = view.findViewById(R.id.SPRuntimeProfile);
        profileDescription = view.findViewById(R.id.TVProfileDescription);

        profiles = WeHavePhonesRuntimeProfiles.loadOrNull(activity);
        ArrayList<String> names = new ArrayList<>();
        if (profiles != null) {
            profileList = profiles.getProfiles();
            for (WeHavePhonesRuntimeProfiles.Profile profile : profileList) names.add(profile.name);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, R.layout.wehavephones_spinner_item, names);
        adapter.setDropDownViewResource(R.layout.wehavephones_spinner_dropdown_item);
        profileSpinner.setAdapter(adapter);
        profileSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View selectedView, int position, long id) {
                selectProfile(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        String selected = WeHavePhonesConfig.getRuntimeProfile(activity);
        int initial = 0;
        for (int i = 0; i < profileList.size(); i++) {
            if (profileList.get(i).name.equals(selected)) {
                initial = i;
                break;
            }
        }
        if (!profileList.isEmpty()) profileSpinner.setSelection(initial, false);

    }

    @Override
    public void onResume() {
        super.onResume();
        // Container management can create, rename, or remove entries while this
        // setup view stays on the back stack.
        refreshContainers();
        importHandler.post(refreshImport);
    }

    @Override public void onPause() {
        importHandler.removeCallbacks(refreshImport);
        super.onPause();
    }

    @Override public void onDestroyView() {
        importHandler.removeCallbacks(refreshImport);
        super.onDestroyView();
    }

    private void renderImport() {
        WowImportService.State state = WowImportService.state();
        Container active = WeHavePhonesContainers.resolve(activity);
        boolean shared = SharedWowInstall.enabled(active);
        importButton.setEnabled(hasContainers && !state.running && !shared);
        sharedButton.setEnabled(hasContainers && !state.running);
        detachSharedButton.setEnabled(shared && !state.running && !BattleNetAgentJobs.isRunning());
        registerSharedButton.setEnabled(shared && !state.running && !BattleNetAgentJobs.isRunning());
        sharedStatus.setText(shared ? "已共享 W: → " + SharedWowInstall.root(active).getPath()
                + "\n点击「登记已有游戏」即可尝试避开战网文件选择器。若要求大量下载请取消。" : "未挂载：不会复制游戏文件");
        manageContainers.setEnabled(!state.running);
        containerSpinner.setEnabled(hasContainers && !state.running);
        cancelImportButton.setVisibility(state.running ? View.VISIBLE : View.GONE);
        importProgress.setVisibility(state.running ? View.VISIBLE : View.GONE);
        importProgress.setIndeterminate(state.total == 0);
        if (state.total > 0) importProgress.setProgress(state.percent());
        importStatus.setVisibility(state.message.isEmpty() ? View.GONE : View.VISIBLE);
        importStatus.setText(state.message);
        importStatus.setTextColor(activity.getColor(state.error ? R.color.wehavephones_error : R.color.wehavephones_text_dim));
        if (!state.running) cancelImportButton.setEnabled(true);
    }

    private boolean sharedBusy() {
        XServerDisplayActivity session = XServerDisplayActivity.getActiveInstance();
        return (session != null && session.isSessionActive()) || OneButtonLauncher.isRunning()
                || ProcessScanner.isWineSessionRunning() || WowImportService.isRunning()
                || BattleNetAgentJobs.isRunning() || RuntimeStageController.isRunning();
    }

    private void chooseShared() {
        if (sharedBusy()) { Toast.makeText(activity, "请先退出战网及游戏", Toast.LENGTH_LONG).show(); return; }
        Container active = WeHavePhonesContainers.resolve(activity);
        if (active == null || !"cn".equals(WeHavePhonesConfig.getGameRegion(activity))) {
            Toast.makeText(activity, "请先在 Setup 创建 China 国服容器并安装国服战网", Toast.LENGTH_LONG).show();
            return;
        }
        android.widget.EditText input = new android.widget.EditText(activity);
        input.setSingleLine(true);
        input.setHint("/storage/emulated/0/Download/World of Warcraft");
        if (SharedWowInstall.enabled(active)) input.setText(SharedWowInstall.root(active).getPath());
        new androidx.appcompat.app.AlertDialog.Builder(activity)
                .setTitle("共享现有国服魔兽目录（零复制）")
                .setMessage("输入包含 Data、.build.info、_forever_ 的完整目录。先退出竖屏魔兽并备份 WTF/Interface。官方战网定位后仍可能写入或下载文件；请勿使用战网卸载。")
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("挂载 W:", (dialog, which) -> {
                    try {
                        if (sharedBusy()) throw new java.io.IOException("请先退出战网及游戏");
                        Container current = WeHavePhonesContainers.resolve(activity);
                        if (current == null || current.id != active.id) throw new java.io.IOException("容器已变化");
                        SharedWowInstall.attach(current, input.getText().toString());
                        WeHavePhonesConfig.setProductDir(activity, "_forever_");
                        renderImport();
                        Toast.makeText(activity, "已挂载，请通过国服战网定位 W: 并启动", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(activity, e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void refreshContainers() {
        ArrayList<Container> containers = new ContainerManager(activity).getContainers();
        hasContainers = !containers.isEmpty();
        containers.sort(Comparator.comparingInt(container -> container.id));
        Container active = WeHavePhonesContainers.resolve(activity);
        ArrayList<String> labels = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < containers.size(); i++) {
            Container container = containers.get(i);
            labels.add(getString(R.string.wehavephones_settings_container_entry, container.getName(), container.id));
            if (active != null && container.id == active.id) selected = i;
        }
        if (containers.isEmpty()) labels.add(getString(R.string.wehavephones_settings_container_empty));

        containerSpinner.setOnItemSelectedListener(null);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, R.layout.wehavephones_spinner_item, labels);
        adapter.setDropDownViewResource(R.layout.wehavephones_spinner_dropdown_item);
        containerSpinner.setAdapter(adapter);
        containerSpinner.setEnabled(hasContainers && !WowImportService.isRunning());
        containerSpinner.setSelection(selected, false);
        containerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View selectedView, int position, long id) {
                if (position < 0 || position >= containers.size()) return;
                Container container = containers.get(position);
                if (container.id == WeHavePhonesConfig.getContainerId(activity)) return;
                if (WowImportService.isRunning()) {
                    Toast.makeText(activity, R.string.wehavephones_import_wait, Toast.LENGTH_LONG).show();
                    refreshContainers();
                    return;
                }
                XServerDisplayActivity session = XServerDisplayActivity.getActiveInstance();
                if ((session != null && session.isSessionActive()) || OneButtonLauncher.isRunning()
                        || ProcessScanner.isWineSessionRunning()) {
                    // Launchers reuse the live Wine session. Changing its target
                    // would otherwise pair another prefix's files with that session.
                    Toast.makeText(activity, R.string.wehavephones_settings_container_busy, Toast.LENGTH_LONG).show();
                    refreshContainers();
                    return;
                }
                WeHavePhonesContainers.remember(activity, container);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void selectProfile(int position) {
        if (profiles == null || position < 0 || position >= profileList.size()) return;
        WeHavePhonesRuntimeProfiles.Profile profile = profileList.get(position);
        WeHavePhonesConfig.setRuntimeProfile(activity, profile.name);
        profileDescription.setText(profile.description);
    }
}
