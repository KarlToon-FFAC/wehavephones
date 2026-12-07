package com.wehavephones.mobile;

import com.wehavephones.container.Container;
import java.io.File;
import java.io.IOException;
import java.util.Map;

/** Explicit zero-copy CN Forever mount. Does not copy, delete or patch game files. */
final class SharedWowInstall {
    private static final String KEY = "sharedWowRoot";
    static final char LETTER = 'W';
    static final String GUEST = "W:\\";
    private SharedWowInstall() {}

    static boolean enabled(Container container) {
        return container != null && !container.getExtra(KEY).isEmpty();
    }

    static File root(Container container) {
        return enabled(container) ? new File(container.getExtra(KEY)) : null;
    }

    static boolean valid(File root) {
        if (root == null || !root.isDirectory() || !root.canRead() || !root.canWrite()
                || !new File(root, "Data").isDirectory()
                || !new File(root, "_forever_/Wow-ARM64.exe").isFile()) return false;
        Map<String, String> row = BattleNetBuildInfo.read(new File(root, ".build.info")).rowFor("wowf");
        return row != null && "1".equals(BattleNetBuildInfo.value(row, "active"))
                && "cn".equalsIgnoreCase(BattleNetBuildInfo.value(row, "branch"))
                && BattleNetBuildInfo.value(row, "version").startsWith("1.60.");
    }

    static void attach(Container container, String input) throws IOException {
        if (container == null) throw new IOException("请先创建国服容器");
        File root = new File(input.trim()).getCanonicalFile();
        String path = root.getPath();
        if (!path.startsWith("/storage/") || path.contains(":") || path.contains("\n") || path.contains("\r"))
            throw new IOException("请选择内部共享存储或 SD 卡中的实际游戏目录");
        if (!valid(root)) throw new IOException("目录无效：需要可读写的 Data、国服 wowf .build.info 和 _forever_/Wow-ARM64.exe");
        StringBuilder drives = new StringBuilder();
        for (String[] drive : container.drivesIterator()) {
            if ("W".equalsIgnoreCase(drive[0])) {
                if (!enabled(container) || !drive[1].equals(container.getExtra(KEY)))
                    throw new IOException("W: 已被占用，请先在容器管理中解除占用");
                continue;
            }
            drives.append(drive[0]).append(':').append(drive[1]);
        }
        drives.append(LETTER).append(':').append(path);
        container.setDrives(drives.toString());
        container.putExtra(KEY, path);
        container.saveData();
    }

    static boolean registered(Container container) {
        if (!enabled(container) || !valid(root(container))) return false;
        File mapped = WeHavePhonesPaths.guestDrives(container).get(LETTER);
        if (mapped == null || !mapped.equals(root(container))) return false;
        BattleNetProductDb db = BattleNetProductDb.read(WeHavePhonesPaths.bnetProductDb(container));
        if (db == null) return false;
        for (BattleNetProductDb.Install install : db.gameInstalls()) {
            if ("wowf".equalsIgnoreCase(install.productCode)
                    && GUEST.equalsIgnoreCase(WowInstallLocation.normalize(install.installPath))) return true;
        }
        return false;
    }

    static void detach(Container container) {
        if (!enabled(container)) return;
        StringBuilder drives = new StringBuilder();
        for (String[] drive : container.drivesIterator()) {
            if ("W".equalsIgnoreCase(drive[0]) && drive[1].equals(container.getExtra(KEY))) continue;
            drives.append(drive[0]).append(':').append(drive[1]);
        }
        container.setDrives(drives.toString());
        container.putExtra(KEY, null);
        container.saveData();
    }
}
