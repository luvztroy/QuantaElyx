package com.quanta.core;

import org.telegram.tlgen.*;
import com.quanta.chats.confirmation.QuantaConfirmation;
import com.quanta.hooks.QuantaJavaHooks;
import com.quanta.others.QuantaBackup;
import com.quanta.settings.QuantaUpdateSheet;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Looper;
import android.os.Process;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
import com.caverock.androidsvg.SVG;
import com.chaquo.python.Python;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadioButton;

public class QuantaTelegram {



    public static class DexEmpty {
        private static final String PACK = "AMRPack1";
        private static int stickerIndex = -1;
        private static String preloadKey;
        private static long preloadAt;
        private static Integer packHash;

        public static void init(String json) {
            QuantaClient.init(json);
        }

        private static int stickerIndex() {
            if (stickerIndex < 0) {
                refreshSticker();
            }
            return stickerIndex;
        }

        private static void refreshSticker() {
            int next;
            do {
                next = (int) (Math.random() * 120);
            } while (next == stickerIndex);
            stickerIndex = next;
            preloadKey = null;
            QuantaClient.i("[dex-empty] sticker chosen pack=" + PACK
                + " index=" + stickerIndex + " refresh=page-open");
        }

        private static int effectiveIndex(MediaDataController media) {
            int index = stickerIndex();
            try {
                TLRPC.TL_messages_stickerSet set =
                    media.getStickerSetByName(PACK);
                if (set != null && set.set != null) {
                    if (packHash != null
                            && packHash.intValue() != set.set.hash) {
                        preloadKey = null;
                        QuantaClient.i("[dex-empty] sticker cache"
                            + " invalidated hash=" + packHash
                            + "->" + set.set.hash);
                    }
                    packHash = set.set.hash;
                }
                if (set != null && set.documents != null
                        && !set.documents.isEmpty()) {
                    index %= set.documents.size();
                }
            } catch (Throwable t) {
                QuantaLog.e("QuantaDexEmpty",
                    "effectiveIndex: caught Throwable", t);
            }
            return index;
        }

        private static void loadSticker(BackupImageView image,
                String source) {
            MediaDataController media = MediaDataController.getInstance(
                UserConfig.selectedAccount);
            if (media == null) {
                QuantaClient.i("[dex-empty] sticker load skipped"
                    + " source=" + source + " reason=no-media");
                return;
            }
            int index = effectiveIndex(media);
            QuantaClient.i("[dex-empty] sticker load start source="
                + source + " pack=" + PACK + " index=" + index);
            media.setPlaceholderImageByIndex(image, PACK, index,
                "320_320");
        }

        public static void preload() {
            try {
                Context context = QuantaClient.context();
                if (context == null) {
                    QuantaClient.i("[dex-empty] sticker preload skipped"
                        + " reason=no-context");
                    return;
                }
                MediaDataController media =
                    MediaDataController.getInstance(
                        UserConfig.selectedAccount);
                if (media == null) {
                    QuantaClient.i("[dex-empty] sticker preload skipped"
                        + " reason=no-media");
                    return;
                }
                int index = effectiveIndex(media);
                String key = UserConfig.selectedAccount + "|" + PACK
                    + "|" + index + "|" + packHash;
                long now = System.currentTimeMillis();
                if (key.equals(preloadKey) && now - preloadAt < 60000) {
                    QuantaClient.i("[dex-empty] sticker preload cache hit"
                        + " pack=" + PACK + " index=" + index);
                    return;
                }
                preloadKey = key;
                preloadAt = now;
                BackupImageView image = new BackupImageView(context);
                image.getImageReceiver()
                    .setAllowLoadingOnAttachedOnly(false);
                loadSticker(image, "preload");
            } catch (Throwable t) {
                QuantaLog.e("QuantaDexEmpty",
                    "preload: caught Throwable", t);
                QuantaClient.d("[dex-empty] sticker preload failed: " + t);
            }
        }

        private static final String[] LINES = {
            "Everything works. Probably not.",
            "Kindly pretend the dex loaded.",
            "getQuantaDex() returned null",
            "Undocumented feature: empty settings",
            "Bugs included. Dex not.",
            "Please adjust with the missing dex.",
            "Changes may or may not load.",
            "Press restart. See what happens.",
        };

        public static View createView(Context context) {
            return createView(context, null, null);
        }

        public static View createView(Context context, String titleText,
                String subtextText) {
            try {
                int lineIndex = (int) (Math.random() * LINES.length);
                QuantaClient.i("[dex-empty] shown language=en"
                    + " line=" + lineIndex
                    + " custom=" + (titleText != null)
                    + " stickerIndex=" + stickerIndex());
                preload();
                LinearLayout layout = new LinearLayout(context);
                layout.setOrientation(LinearLayout.VERTICAL);
                layout.setGravity(Gravity.CENTER);
                layout.setBackgroundColor(0);
                layout.setMinimumHeight(AndroidUtilities.dp(560));
                layout.setPadding(AndroidUtilities.dp(32),
                    AndroidUtilities.dp(24), AndroidUtilities.dp(32),
                    AndroidUtilities.dp(24));
                BackupImageView sticker = new BackupImageView(context);
                sticker.setBackgroundColor(0);
                layout.addView(sticker, LayoutHelper.createLinear(
                    160, 160, Gravity.CENTER, 0, 0, 0, 20));
                loadSticker(sticker, "empty-state");
                TextView title = new TextView(context);
                title.setText(titleText != null ? titleText
                    : LINES[lineIndex]);
                title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                title.setTypeface(Typeface.DEFAULT_BOLD);
                title.setGravity(Gravity.CENTER);
                title.setTextColor(Theme.getColor(
                    Theme.key_dialogTextBlack));
                layout.addView(title, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT,
                    LayoutHelper.WRAP_CONTENT));
                TextView subtext = new TextView(context);
                subtext.setText(subtextText != null ? subtextText
                    : QuantaClient.string("dex_empty_subtext",
                        "Quanta couldn't load its dex, so settings are"
                        + " unavailable. Check your connection and"
                        + " try again."));
                subtext.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                subtext.setGravity(Gravity.CENTER);
                subtext.setLineSpacing(AndroidUtilities.dp(3), 1f);
                subtext.setTextColor(Theme.getColor(
                    Theme.key_dialogTextGray3));
                layout.addView(subtext, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT,
                    LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
                final TextView retry = new TextView(context);
                retry.setText(QuantaClient.string("dex_setup_retry", "Retry"));
                retry.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                retry.setTypeface(Typeface.DEFAULT_BOLD);
                retry.setGravity(Gravity.CENTER);
                retry.setTextColor(Theme.getColor(
                    Theme.key_featuredStickers_addButton));
                retry.setPadding(AndroidUtilities.dp(24),
                    AndroidUtilities.dp(10), AndroidUtilities.dp(24),
                    AndroidUtilities.dp(10));
                retry.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        QuantaClient.i("[dex-empty] retry tapped");
                        retry.setEnabled(false);
                        QuantaClient.newThread(new Runnable() {
                            public void run() {
                                QuantaDexSheet.ensure("{}");
                                QuantaClient.i("[dex-empty] retry result ready="
                                    + QuantaDexLoader.isReady(QuantaClient.dex));
                                QuantaClient.post(new Runnable() {
                                    public void run() {
                                        retry.setEnabled(true);
                                    }
                                });
                            }
                        }).start();
                    }
                });
                layout.addView(retry, LayoutHelper.createLinear(
                    LayoutHelper.WRAP_CONTENT,
                    LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 16, 0, 0));
                return layout;
            } catch (Throwable t) {
                QuantaLog.e("QuantaDexEmpty",
                    "createView: caught Throwable", t);
                QuantaClient.e("[dex-empty] shown failed: " + t);
                TextView fallback = new TextView(context);
                fallback.setText(subtextText != null ? subtextText
                    : QuantaClient.string("dex_empty_subtext",
                        "Quanta couldn't load its dex, so settings are"
                        + " unavailable. Check your connection and"
                        + " try again."));
                fallback.setGravity(Gravity.CENTER);
                fallback.setPadding(AndroidUtilities.dp(32),
                    AndroidUtilities.dp(48), AndroidUtilities.dp(32),
                    AndroidUtilities.dp(48));
                fallback.setTextColor(Theme.getColor(
                    Theme.key_dialogTextGray3));
                return fallback;
            }
        }
    }

    public static class Deeplink {
        public static void init(String json) {
            QuantaClient.init(json);
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    preloadLogSticker();
                    DexEmpty.preload();
                }
            });
        }

        static Object lastFragment() {
            try {
                Class<?> launchClass = Class.forName("org.telegram.ui.LaunchActivity");
                return launchClass.getMethod("getLastFragment").invoke(null);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "lastFragment: caught Throwable", ignored);
                return null;
            }
        }

        static void openSettings(final String alias) {
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    try {
                        QuantaClient.python("nativeOpenSettings",
                            alias == null ? "" : alias);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaDeeplink", "run: caught Throwable", t);
                        QuantaClient.e("[deeplink] open quanta settings failed: " + t);
                    }
                }
            });
        }

        public static void restartApp() {
            QuantaClient.i("[deeplink] tg://restart received");
            try {
                Context context = QuantaClient.context();
                if (context == null) {
                    return;
                }
                Intent intent = context.getPackageManager()
                    .getLaunchIntentForPackage(context.getPackageName());
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                context.startActivity(intent);
                Process.killProcess(Process.myPid());
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "restartApp: caught Throwable", t);
                QuantaClient.e("[deeplink] restart failed: " + t);
            }
        }

        static void simpleBulletin(String text, String iconField) {
            try {
                Object fragment = lastFragment();
                if (fragment == null) {
                    throw new RuntimeException("no fragment");
                }
                Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
                int icon = rawClass.getField(iconField).getInt(null);
                Class<?> factoryClass =
                    Class.forName("org.telegram.ui.Components.BulletinFactory");
                Object factory = factoryClass.getMethod("of",
                    Class.forName("org.telegram.ui.ActionBar.BaseFragment"))
                    .invoke(null, fragment);
                Object bulletin = factory.getClass().getMethod("createSimpleBulletin",
                    int.class, CharSequence.class).invoke(factory, icon, text);
                bulletin.getClass().getMethod("show", boolean.class).invoke(bulletin, true);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "simpleBulletin: caught Throwable", t);
                QuantaClient.bulletin("info", text);
            }
        }

        static void copyQuantaId() {
            try {
                QuantaClient.i("[deeplink] tg://telegramid received");
                String id = QuantaServerConfig.quantaId();
                if (id == null || id.length() == 0) {
                    simpleBulletin(QuantaClient.string(
                        "quanta_id_unavailable",
                        "Quanta ID unavailable"), "error");
                    QuantaClient.w("[deeplink] copy Quanta ID failed: "
                        + "no code enrolled yet");
                    return;
                }
                AndroidUtilities.addToClipboard(id);
                simpleBulletin(QuantaClient.string(
                    "quanta_id_copied", "Quanta ID copied"), "copy");
                QuantaClient.i("[deeplink] Quanta ID copied");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink",
                    "copyQuantaId: caught Throwable", t);
                QuantaClient.e("[deeplink] copy Quanta ID failed: " + t);
            }
        }

        private static Bitmap logStickerBitmap;
        private static String logStickerKey;
        private static Integer logPackHash;
        private static boolean logStickerPending;

        static String logPackName() {
            return "lidreron";
        }

        static File logStickerFile() {
            if (QuantaClient.filesDir == null
                    || QuantaClient.filesDir.length() == 0) {
                return null;
            }
            return new File(new File(QuantaClient.filesDir, "quanta"),
                "log-sticker-" + UserConfig.selectedAccount + ".png");
        }

        static boolean loadLogStickerDisk(String key) {
            try {
                File file = logStickerFile();
                if (file == null || !file.isFile() || file.length() == 0) {
                    return false;
                }
                Bitmap bitmap = BitmapFactory.decodeFile(file.getPath());
                if (bitmap == null || bitmap.isRecycled()) {
                    return false;
                }
                logStickerBitmap = bitmap;
                logStickerKey = key;
                QuantaClient.i("[deeplink] log sticker disk cache hit"
                    + " pack=" + logPackName());
                return true;
            } catch (Throwable t) {
                QuantaClient.d("[deeplink] log sticker disk cache failed: " + t);
                return false;
            }
        }

        static void saveLogStickerDisk(Bitmap bitmap) {
            QuantaClient.newThread(() -> {
                try {
                    File file = logStickerFile();
                    if (file == null || bitmap == null || bitmap.isRecycled()) {
                        return;
                    }
                    file.getParentFile().mkdirs();
                    File tmp = new File(file.getPath() + ".tmp");
                    FileOutputStream out = new FileOutputStream(tmp);
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                    out.close();
                    if (tmp.renameTo(file)) {
                        QuantaClient.i("[deeplink] log sticker disk cached"
                            + " pack=" + logPackName());
                    }
                } catch (Throwable t) {
                    QuantaClient.d("[deeplink] log sticker disk save failed: " + t);
                }
            }).start();
        }

        static void noteLogPackHash(
                TLRPC.TL_messages_stickerSet set) {
            if (set == null || set.set == null) {
                return;
            }
            if (logPackHash != null
                    && logPackHash.intValue() != set.set.hash) {
                logStickerBitmap = null;
                logStickerKey = null;
                File cached = logStickerFile();
                if (cached != null) {
                    cached.delete();
                }
                QuantaClient.i("[deeplink] log sticker cache invalidated"
                    + " hash=" + logPackHash + "->" + set.set.hash);
            }
            logPackHash = set.set.hash;
        }

        static void preloadLogSticker() {
            try {
                String pack = logPackName();
                if (pack == null || pack.length() == 0) {
                    QuantaClient.i("[deeplink] log sticker preload"
                        + " skipped reason=no-pack");
                    return;
                }
                String key = UserConfig.selectedAccount + "|" + pack;
                try {
                    MediaDataController media = MediaDataController
                        .getInstance(UserConfig.selectedAccount);
                    if (media != null) {
                        noteLogPackHash(media.getStickerSetByName(pack));
                    }
                } catch (Throwable ignored) {
                }
                if (logStickerBitmap != null
                        && key.equals(logStickerKey)) {
                    QuantaClient.i("[deeplink] log sticker preload"
                        + " cache hit pack=" + pack);
                    return;
                }
                if (loadLogStickerDisk(key)) {
                    return;
                }
                if (logStickerPending) {
                    QuantaClient.i("[deeplink] log sticker preload"
                        + " pending pack=" + pack);
                    return;
                }
                Context context = QuantaClient.context();
                if (context == null) {
                    QuantaClient.i("[deeplink] log sticker preload"
                        + " skipped reason=no-context");
                    return;
                }
                BackupImageView image = new BackupImageView(context);
                image.getImageReceiver()
                    .setAllowLoadingOnAttachedOnly(false);
                QuantaClient.i("[deeplink] log sticker preload start"
                    + " pack=" + pack);
                loadLogSticker(image);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink",
                    "preloadLogSticker: caught Throwable", t);
                QuantaClient.d("[deeplink] log sticker preload failed: "
                    + t);
            }
        }

        static boolean loadLogSticker(final BackupImageView avatarView) {
            try {
                String pack = logPackName();
                if (pack == null || pack.length() == 0) {
                    return false;
                }
                final String packName = pack;
                final String key = UserConfig.selectedAccount + "|"
                    + packName;
                if (logStickerBitmap != null
                        && !logStickerBitmap.isRecycled()
                        && key.equals(logStickerKey)) {
                    avatarView.setImageBitmap(logStickerBitmap);
                    QuantaClient.i("[deeplink] log sticker cache hit"
                        + " pack=" + packName);
                    return true;
                }
                if (loadLogStickerDisk(key)) {
                    avatarView.setImageBitmap(logStickerBitmap);
                    return true;
                }
                try {
                    avatarView.getImageReceiver().setDelegate(
                        new org.telegram.messenger.ImageReceiver
                                .ImageReceiverDelegate() {
                            public void didSetImage(
                                    org.telegram.messenger.ImageReceiver
                                        receiver, boolean set,
                                    boolean thumb, boolean memCache) {
                                Bitmap loaded = receiver.getBitmap();
                                if (set && !thumb && loaded != null
                                        && !loaded.isRecycled()) {
                                    logStickerBitmap = loaded;
                                    logStickerKey = key;
                                    logStickerPending = false;
                                    saveLogStickerDisk(loaded);
                                    QuantaClient.i("[deeplink] log sticker"
                                        + " cached pack=" + packName);
                                }
                            }
                        });
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink",
                        "log sticker delegate failed", t);
                }
                MediaDataController media = MediaDataController.getInstance(
                    UserConfig.selectedAccount);
                if (media == null) {
                    return false;
                }
                // Same loading method exteraGram PluginCell uses for
                // plugin icon stickers.
                avatarView.getImageReceiver().setAutoRepeat(1);
                logStickerPending = true;
                media.setPlaceholderImageByIndex(avatarView, packName, 61,
                    "160_160");
                QuantaClient.i("[deeplink] log sticker load start pack="
                    + packName + " index=61 method=placeholder");
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "loadLogSticker: caught Throwable", t);
                QuantaClient.d("[deeplink] log sticker failed: " + t);
                return false;
            }
        }

        static void sendLogs() {
            try {
                QuantaClient.i("[deeplink] tg://log received");
                preloadLogSticker();
                final Object fragment = lastFragment();
                if (fragment == null) {
                    return;
                }
                String clsName = "";
                try {
                    clsName = fragment.getClass().getName();
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogs: caught Throwable", ignored);
                }
                if (!clsName.contains("ChatActivity")) {
                    QuantaClient.bulletin("error", "Open a chat first");
                    return;
                }
                long dialogId;
                try {
                    dialogId = (Long) fragment.getClass().getMethod("getDialogId")
                        .invoke(fragment);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogs: caught Throwable", ignored);
                    return;
                }
                String report = null;
                try {
                    report = Diagnostics.buildDiagnosticsReport();
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogs: caught Throwable", t);
                    QuantaClient.e("[deeplink] diagnostics report failed: " + t);
                }
                if (report != null && report.length() > 1024) {
                    report = report.substring(0, 1024);
                }
                final String caption = report;
                File logFile = LogViewer.logFile();
                if (logFile == null || !logFile.exists()) {
                    return;
                }
                final String logPath = logFile.getPath();
                final long did = dialogId;
                Context context = null;
                try {
                    context = (Context) fragment.getClass().getMethod("getContext")
                        .invoke(fragment);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogs: caught Throwable", ignored);
                }
                if (context == null) {
                    context = QuantaClient.context();
                }
                if (context == null) {
                    return;
                }
                final Context ctx = context;
                Object provider = null;
                try {
                    provider = fragment.getClass().getMethod("getResourceProvider")
                        .invoke(fragment);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogs: caught Throwable", ignored);
                }
                final BottomSheet bottomSheet = new BottomSheet(ctx, false,
                    (Theme.ResourcesProvider) provider);
                bottomSheet.setApplyBottomPadding(false);
                bottomSheet.setApplyTopPadding(false);
                bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray));
                FrameLayout root = new FrameLayout(ctx);
                root.setBackground(SheetUi.sheetBackground(
                    Theme.getColor(Theme.key_windowBackgroundGray)));
                ScrollView scrollView = new ScrollView(ctx);
                root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0));
                LinearLayout contentLayout = new LinearLayout(ctx);
                contentLayout.setOrientation(LinearLayout.VERTICAL);
                scrollView.addView(contentLayout,
                    LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));
                SheetUi.addHandle(ctx, contentLayout, 14);
                BackupImageView stickerView = new BackupImageView(ctx);
                stickerView.setRoundRadius(AndroidUtilities.dp(16));
                contentLayout.addView(stickerView, LayoutHelper.createLinear(160, 160,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));
                loadLogSticker(stickerView);
                TextView titleView = SheetUi.text(ctx, 20,
                    Theme.getColor(Theme.key_dialogTextBlack), true, Gravity.CENTER);
                titleView.setText(QuantaDexLoader.str(
                    QuantaStrings.DEEPLINK_REPORT_TITLE, "Quanta! report"));
                contentLayout.addView(titleView, LayoutHelper.createLinear(-1, -2,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 12, 16, 0));
                TextView subtitleView = SheetUi.text(ctx, 14,
                    Theme.getColor(Theme.key_dialogTextGray3), false, Gravity.CENTER);
                subtitleView.setText(QuantaDexLoader.str(
                    QuantaStrings.DEEPLINK_REPORT_SUBTITLE,
                    "You are about to send diagnostic report to this chat! "
                    + "It may contain your device info and other details for debugging"));
                contentLayout.addView(subtitleView, LayoutHelper.createLinear(-1, -2,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 2, 16, 0));
                contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100));
                LinearLayout footer = SheetUi.footer(ctx, LinearLayout.HORIZONTAL,
                    Theme.getColor(Theme.key_windowBackgroundGray));
                root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));
                TextView sendButton = SheetUi.primaryButton(ctx,
                    QuantaClient.string("send", "Send"));
                sendButton.setSingleLine(true);
                sendButton.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        try {
                            bottomSheet.dismiss();
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaDeeplink", "onClick: caught Throwable", ignored);
                        }
                        try {
                            sendLogDocument(fragment, did, logPath, caption);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaDeeplink", "onClick: caught Throwable", t);
                            QuantaClient.e("[deeplink] send logs failed: " + t);
                        }
                    }
                });
                footer.addView(sendButton, LayoutHelper.createLinear(-1, 50,
                    Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                bottomSheet.setCustomView(root);
                bottomSheet.show();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogs: caught Throwable", t);
                QuantaClient.e("[deeplink] send logs failed: " + t);
            }
        }

        static void sendLogDocument(Object fragment, long dialogId, String logPath,
                String report) throws Exception {
            QuantaClient.i("[deeplink] send logs started dialog=" + dialogId);
            File copy = LogViewer.sendableCopy(QuantaClient.context(),
                new File(logPath));
            logPath = copy.getPath();
            Class<?> accountClass = Class.forName("org.telegram.messenger.AccountInstance");
            Object account = accountClass.getMethod("getInstance", int.class)
                .invoke(null, UserConfig.selectedAccount);
            ArrayList<String> paths = new ArrayList<String>();
            paths.add(logPath);
            ArrayList<String> originalPaths = new ArrayList<String>();
            originalPaths.add(logPath);
            Class<?> quoteClass =
                Class.forName("org.telegram.tgnet.TLRPC$TL_messageEntityBlockquote");
            Object quoteEntity = quoteClass.newInstance();
            quoteClass.getField("offset").set(quoteEntity, 0);
            quoteClass.getField("length").set(quoteEntity, report.length());
            quoteClass.getField("collapsed").set(quoteEntity, true);
            ArrayList<Object> captionEntities = new ArrayList<Object>();
            captionEntities.add(quoteEntity);
            Object replyToMsg = null;
            long topicId = 0;
            try {
                Object topicIdValue = fragment.getClass().getMethod("getTopicId").invoke(fragment);
                if (topicIdValue instanceof Number) {
                    topicId = ((Number) topicIdValue).longValue();
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogDocument: caught Throwable", ignored);
            }
            if (topicId != 0) {
                try {
                    Object messagesController = account.getClass()
                        .getMethod("getMessagesController").invoke(account);
                    Object topicsController = messagesController.getClass()
                        .getMethod("getTopicsController").invoke(messagesController);
                    Object topic = topicsController.getClass()
                        .getMethod("findTopic", long.class, long.class)
                        .invoke(topicsController, -dialogId, topicId);
                    if (topic != null) {
                        Object startMessage = topic.getClass()
                            .getField("topicStartMessage").get(topic);
                        if (startMessage != null) {
                            Class<?> messageClass =
                                Class.forName("org.telegram.messenger.MessageObject");
                            Object msg = messageClass.getConstructor(int.class,
                                Class.forName("org.telegram.tgnet.TLRPC$Message"),
                                boolean.class, boolean.class)
                                .newInstance(UserConfig.selectedAccount, startMessage,
                                    false, false);
                            messageClass.getField("isTopicMainMessage").set(msg, true);
                            replyToMsg = msg;
                        }
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogDocument: caught Throwable", t);
                    QuantaClient.e("[deeplink] topic reply failed: " + t);
                }
            }
            long monoForumPeerId = 0;
            try {
                monoForumPeerId = (Long) fragment.getClass()
                    .getMethod("getSendMonoForumPeerId").invoke(fragment);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "sendLogDocument: caught Throwable", ignored);
            }
            Method send = null;
            Class<?> helperClass = Class.forName("org.telegram.messenger.SendMessagesHelper");
            for (Method method : helperClass.getMethods()) {
                if (!"prepareSendingDocuments".equals(method.getName())) {
                    continue;
                }
                Class<?>[] types = method.getParameterTypes();
                if (types.length == 23 && types[7] == long.class && types[13] == boolean.class) {
                    send = method;
                    break;
                }
            }
            if (send == null) {
                throw new RuntimeException("prepareSendingDocuments not found");
            }
            send.invoke(null, account, paths, originalPaths, null, report, captionEntities,
                "text/plain", dialogId, replyToMsg, replyToMsg, null, null, null, true,
                0, 0, null, null, 0, false, 0, monoForumPeerId, null);
            QuantaClient.i("[deeplink] send logs queued path=" + logPath
                + " size=" + copy.length());
        }

        private static void telemetry(String result, String reason, String detail) {
            QuantaServerConfig.Telemetry.event("deeplink", result, reason, detail, 0);
        }

        public static boolean handle(String url) {
            try {
                if ("tg://restart".equals(url)) {
                    telemetry("ok", "", "restart");
                    QuantaClient.runUi(new Runnable() {
                        public void run() {
                            restartApp();
                        }
                    });
                    return true;
                }
                if ("tg://log".equals(url)) {
                    telemetry("ok", "", "log");
                    QuantaClient.runUi(new Runnable() {
                        public void run() {
                            sendLogs();
                        }
                    });
                    return true;
                }
                if ("tg://telegramid".equals(url)) {
                    telemetry("ok", "", "telegramid");
                    QuantaClient.runUi(new Runnable() {
                        public void run() {
                            copyQuantaId();
                        }
                    });
                    return true;
                }
                Uri parsed = Uri.parse(url);
                if (!"tg".equalsIgnoreCase(parsed.getScheme())) {
                    return false;
                }
                if (!"quanta".equalsIgnoreCase(parsed.getHost())) {
                    return false;
                }
                String path = parsed.getPath();
                if (path == null) {
                    path = "";
                }
                while (path.endsWith("/") && path.length() > 0) {
                    path = path.substring(0, path.length() - 1);
                }
                if (path.length() == 0) {
                    path = "/";
                }
                if ("/settings".equals(path)) {
                    String requested = parsed.getQueryParameter("s");
                    final String target = requested != null
                        && (requested.equals("debug")
                            || requested.startsWith("debug:"))
                        ? null : requested;
                    if (target == null && requested != null) {
                        QuantaClient.i("[deeplink] debug deeplink blocked, long press only");
                    }
                    QuantaClient.i("[deeplink] tg://quanta/settings s=" + target);
                    telemetry("ok", "", "settings");
                    openSettings(target);
                    return true;
                }
                if ("/".equals(path) && parsed.getQueryParameterNames().contains("update")) {
                    QuantaClient.i("[deeplink] tg://quanta?update received");
                    telemetry("ok", "", "update");
                    QuantaClient.runUi(new Runnable() {
                        public void run() {
                            try {
                                Object shown = QuantaClient.python("nativeShowUpdateSheet");
                                boolean ok = shown != null && Boolean.TRUE.equals(
                                    ((com.chaquo.python.PyObject) shown).toJava(Boolean.class));
                                if (ok) {
                                    QuantaClient.i("[deeplink] tg://quanta?update branch selector opened");
                                } else {
                                    QuantaClient.e("[deeplink] tg://quanta?update branch selector open failed");
                                }
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaDeeplink",
                                    "update deeplink failed", t);
                                QuantaClient.e("[deeplink] tg://quanta?update branch selector open failed: " + t);
                            }
                        }
                    });
                    return true;
                }
                if ("/".equals(path)) {
                    QuantaClient.i("[deeplink] tg://quanta received");
                    telemetry("ok", "", "quanta");
                    openSettings(null);
                    return true;
                }
                if ("/restart".equals(path)) {
                    telemetry("ok", "", "restart");
                    QuantaClient.runUi(new Runnable() {
                        public void run() {
                            restartApp();
                        }
                    });
                    return true;
                }
                QuantaClient.i("[deeplink] tg://quanta unknown path " + path + ", opening settings");
                telemetry("failed", "unknown_path", "quanta");
                openSettings(null);
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDeeplink", "handle: caught Throwable", t);
                QuantaClient.e("[deeplink] handle_quanta_link failed: " + t);
                telemetry("failed", "exception", "quanta");
            }
            return false;
        }
    }

    public static class BotStart {
        private static final String BOT_USERNAME = "QuantaHelperbot";
        private static volatile long cachedPeerId = -1;
        private static volatile int cachedPeerAccount = -1;

        public static boolean hasBotDialog(int account) {
            try {
                MessagesController controller = MessagesController.getInstance(account);
                TLGen_User bot = controller.getUser(BOT_USERNAME);
                if (bot == null) {
                    return false;
                }
                return controller.getDialog(bot.id) != null;
            } catch (Throwable ignored) {
                return false;
            }
        }

        public static String startBot(int account) {
            return startBot(account, "/start");
        }

        public static String startBot(int account, String text) {
            long peerId = resolveBotPeer(account);
            if (peerId <= 0 || peerId == Long.MAX_VALUE) {
                return "resolve_failed";
            }
            final int[] ackId = new int[]{0};
            final CountDownLatch ackLatch = new CountDownLatch(1);
            NotificationCenter.NotificationCenterDelegate observer = (id, acc, args) -> {
                if (args == null || args.length < 4
                        || !(args[1] instanceof Number) || !(args[3] instanceof Number)
                        || ((Number) args[3]).longValue() != peerId
                        || ((Number) args[1]).intValue() <= 0
                        || !isStartText(account, args, text)) {
                    return;
                }
                ackId[0] = ((Number) args[1]).intValue();
                ackLatch.countDown();
            };
            setObserver(account, observer, true);
            try {
                if (!sendStart(account, peerId, text)) {
                    return "send_failed";
                }
                try {
                    ackLatch.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }
            } finally {
                setObserver(account, observer, false);
            }
            if (ackId[0] <= 0) {
                return "timeout";
            }
            return deleteStart(account, peerId, ackId[0]) ? "ok" : "delete_failed";
        }

        private static long resolveBotPeer(int account) {
            if (cachedPeerAccount == account && cachedPeerId > 0) {
                return cachedPeerId;
            }
            try {
                TLGen_User known = MessagesController.getInstance(account)
                    .getUser(BOT_USERNAME);
                if (known != null && known.id > 0) {
                    cachedPeerId = known.id;
                    cachedPeerAccount = account;
                    return known.id;
                }
            } catch (Throwable ignored) {
            }
            final long[] peer = new long[]{-1};
            final CountDownLatch latch = new CountDownLatch(1);
            QuantaClient.post(() -> {
                try {
                    MessagesController.getInstance(account).getUserNameResolver().resolve(BOT_USERNAME, resolved -> {
                        peer[0] = resolved == null ? -1 : resolved;
                        latch.countDown();
                    });
                } catch (Throwable t) {
                    QuantaLog.e("QuantaBotStart", "resolve: caught Throwable", t);
                    latch.countDown();
                }
            });
            try {
                latch.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            if (peer[0] > 0 && peer[0] != Long.MAX_VALUE) {
                cachedPeerId = peer[0];
                cachedPeerAccount = account;
            }
            return peer[0];
        }

        private static boolean sendStart(int account, long peerId, String text) {
            final boolean[] sent = new boolean[]{false};
            final CountDownLatch latch = new CountDownLatch(1);
            QuantaClient.post(() -> {
                try {
                    SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        text, peerId, null, null, null, true, null, null, null, true, 0, 0, null, false);
                    try {
                        params.entities = AccountInstance.getInstance(account).getMediaDataController()
                            .getEntities(new CharSequence[]{text}, true);
                    } catch (Throwable ignored) {
                    }
                    setBypass(true);
                    try {
                        SendMessagesHelper.getInstance(account).sendMessage(params);
                        sent[0] = true;
                    } finally {
                        setBypass(false);
                    }
                } catch (Throwable t) {
                    QuantaLog.e("QuantaBotStart", "send: caught Throwable", t);
                } finally {
                    latch.countDown();
                }
            });
            try {
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            return sent[0];
        }

        private static boolean isStartText(int account, Object[] args, String text) {
            try {
                if (args[2] instanceof TLRPC.Message) {
                    return text.equals(((TLRPC.Message) args[2]).message);
                }
                if (args[2] instanceof MessageObject) {
                    MessageObject message = (MessageObject) args[2];
                    return message.messageOwner != null && text.equals(message.messageOwner.message);
                }
                MessageObject message = MessagesController.getInstance(account)
                    .dialogMessagesByIds.get(((Number) args[1]).intValue());
                return message != null && message.messageOwner != null
                    && text.equals(message.messageOwner.message);
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static void setObserver(int account,
                NotificationCenter.NotificationCenterDelegate observer, boolean add) {
            final CountDownLatch latch = new CountDownLatch(1);
            QuantaClient.post(() -> {
                try {
                    if (add) {
                        NotificationCenter.getInstance(account)
                            .addObserver(observer, NotificationCenter.messageReceivedByServer);
                    } else {
                        NotificationCenter.getInstance(account)
                            .removeObserver(observer, NotificationCenter.messageReceivedByServer);
                    }
                } catch (Throwable t) {
                    QuantaLog.e("QuantaBotStart", "observer: caught Throwable", t);
                } finally {
                    latch.countDown();
                }
            });
            try {
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
        }

        private static boolean deleteStart(int account, long peerId, int messageId) {
            final boolean[] done = new boolean[]{false};
            final CountDownLatch latch = new CountDownLatch(1);
            QuantaClient.post(() -> {
                try {
                    ArrayList<Integer> ids = new ArrayList<>();
                    ids.add(messageId);
                    MessagesController.getInstance(account).deleteMessages(ids, null, null, peerId, 0, true, 0);
                    done[0] = true;
                } catch (Throwable t) {
                    QuantaLog.e("QuantaBotStart", "delete: caught Throwable", t);
                } finally {
                    latch.countDown();
                }
            });
            try {
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            return done[0];
        }

        public static String inlineBind(int account, String token) {
            long bindStart = System.currentTimeMillis();
            QuantaClient.i("[inlinebind] start");
            try {
                long peerId = resolveBotPeer(account);
                if (peerId <= 0 || peerId == Long.MAX_VALUE) {
                    QuantaClient.w("[inlinebind] failed resolve");
                    return "resolve_failed";
                }
                final String[] result = new String[]{"timeout"};
                final CountDownLatch latch = new CountDownLatch(1);
                QuantaClient.post(() -> {
                    try {
                        MessagesController controller =
                            MessagesController.getInstance(account);
                        TLGen_User bot = controller.getUser(peerId);
                        if (bot == null) {
                            result[0] = "bot_unknown";
                            latch.countDown();
                            return;
                        }
                        Class<?> reqClass = Class.forName(
                            "org.telegram.tlgen.TLMethod_messages_getInlineBotResults");
                        Object req = reqClass.getDeclaredConstructor().newInstance();
                        reqClass.getField("bot").set(req, controller.getInputUser(bot));
                        Class<?> peerClass = Class.forName(
                            "org.telegram.tlgen.TLGen_InputPeer_inputPeerEmpty");
                        reqClass.getField("peer").set(req,
                            peerClass.getDeclaredConstructor().newInstance());
                        reqClass.getField("query").set(req, token);
                        reqClass.getField("offset").set(req, "");
                        Class<?> delegateClass = Class.forName(
                            "org.telegram.tgnet.RequestDelegate");
                        Object delegate = java.lang.reflect.Proxy.newProxyInstance(
                            delegateClass.getClassLoader(),
                            new Class<?>[]{delegateClass},
                            (proxy, method, args) -> {
                                Object error = args != null && args.length > 1
                                    ? args[1] : null;
                                if (error == null) {
                                    result[0] = "ok";
                                } else {
                                    String text = "";
                                    try {
                                        Object value = error.getClass()
                                            .getField("text").get(error);
                                        text = value == null ? "" : String.valueOf(value);
                                    } catch (Throwable ignored) {
                                    }
                                    result[0] = text.length() > 0
                                        ? "error_" + text : "error";
                                }
                                latch.countDown();
                                return null;
                            });
                        Class<?> managerClass = Class.forName(
                            "org.telegram.tgnet.ConnectionsManager");
                        Object manager = managerClass
                            .getMethod("getInstance", int.class)
                            .invoke(null, account);
                        Class<?> objectClass = Class.forName(
                            "org.telegram.tgnet.TLMethod");
                        managerClass
                            .getMethod("sendRequest", objectClass, delegateClass)
                            .invoke(manager, req, delegate);
                    } catch (Throwable t) {
                        QuantaLog.e("QuantaBotStart", "inlineBind: caught Throwable", t);
                        result[0] = "failed_" + t.getClass().getSimpleName();
                        latch.countDown();
                    }
                });
                latch.await(20, TimeUnit.SECONDS);
                if ("ok".equals(result[0])) {
                    QuantaClient.i("[inlinebind] ok inlinebind_ms="
                        + (System.currentTimeMillis() - bindStart));
                } else {
                    QuantaClient.w("[inlinebind] failed " + result[0]
                        + " inlinebind_ms=" + (System.currentTimeMillis() - bindStart));
                }
                return result[0];
            } catch (Throwable t) {
                QuantaClient.w("[inlinebind] failed " + t);
                return "failed";
            }
        }

        private static void setBypass(boolean on) {
            try {
                Class<?> confirmation = Class.forName("com.quanta.chats.confirmation.QuantaConfirmation");
                Field flag = confirmation.getDeclaredField("isResending");
                flag.setAccessible(true);
                flag.setBoolean(null, on);
            } catch (Throwable ignored) {
            }
            try {
                Class<?> hooks = Class.forName("com.quanta.hooks.QuantaJavaHooks");
                Field flag = hooks.getDeclaredField("fwdInchatBypass");
                flag.setAccessible(true);
                flag.setBoolean(null, on);
            } catch (Throwable ignored) {
            }
        }
    }

    public static class Announcement {
        private static final AtomicBoolean queued = new AtomicBoolean(false);
        private static final AtomicInteger generation = new AtomicInteger(0);
        private static final Set<String> shown = new HashSet<String>();
        private static Class<?> updateSheetCls = null;
        private static String updateSheetDex = null;

        public static void init(String json) {
            QuantaClient.init(json);
        }

        public static void clear() {
            generation.incrementAndGet();
            queued.set(false);
            synchronized (shown) {
                shown.clear();
            }
            updateSheetCls = null;
            updateSheetDex = null;
        }

        public static void maybeShow(final String iconJson) {
            if (QuantaClient.closed || !queued.compareAndSet(false, true)) {
                return;
            }
            final int gen = generation.get();
            QuantaClient.newThread(new Runnable() {
                public void run() {
                    try {
                        runWait(iconJson, gen);
                    } finally {
                        if (gen == generation.get()) {
                            queued.set(false);
                        }
                    }
                }
            }).start();
        }

        private static boolean alive(int gen) {
            return gen == generation.get() && !QuantaClient.closed;
        }

        private static void runWait(String iconJson, int gen) {
            try {
                for (int attempt = 0; attempt < 30; attempt++) {
                    if (!alive(gen)) {
                        return;
                    }
                    String raw = QuantaServerConfig.announcementJson();
                    JSONObject data = raw == null ? null : new JSONObject(raw);
                    if (data == null || data.length() == 0) {
                        return;
                    }
                    String seenKey = seenKey(data);
                    if (seenKey == null) {
                        Thread.sleep(2000);
                        continue;
                    }
                    synchronized (shown) {
                        if (shown.contains(seenKey)) {
                            return;
                        }
                    }
                    if (QuantaClient.truthy(QuantaClient.storeGet(seenKey))) {
                        return;
                    }
                    if (!blocked()) {
                        Boolean result = showOnUi(data, seenKey, iconJson);
                        if (result == null) {
                            return;
                        }
                        if (result.booleanValue()) {
                            synchronized (shown) {
                                shown.add(seenKey);
                            }
                            QuantaClient.i("[announcement] shown id=" + data.opt("id")
                                + " version=" + data.opt("version"));
                            return;
                        }
                    }
                    Thread.sleep(2000);
                }
                QuantaClient.i("[announcement] not shown, will retry next fetch");
            } catch (Throwable t) {
                QuantaClient.e("[announcement] show failed: " + t);
            }
        }

        private static String seenKey(JSONObject data) {
            return "announcement_seen_all_" + data.opt("id")
                + "_" + data.opt("version");
        }

        private static boolean blocked() {
            try {
                if (QuantaDexSheet.isShowing()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            try {
                if (QuantaDexLoader.isReady(QuantaClient.dex) && updateSheetActive()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            String name;
            try {
                name = SheetUi.lastFragmentName();
                if (name == null) {
                    name = "";
                }
            } catch (Throwable t) {
                name = "";
            }
            if (name.length() == 0 || name.endsWith("ChatActivity")) {
                return true;
            }
            return launchActivity() == null;
        }

        private static boolean updateSheetActive() throws Exception {
            if (updateSheetCls == null || !QuantaClient.dex.equals(updateSheetDex)) {
                android.content.Context ctx = QuantaClient.context();
                ClassLoader loader = ctx == null
                    ? Announcement.class.getClassLoader()
                    : ctx.getClass().getClassLoader();
                updateSheetCls = QuantaDexLoader.loadClass("settings.dex",
                    "com.quanta.settings.QuantaUpdateSheet", loader);
                updateSheetDex = QuantaClient.dex;
            }
            if (updateSheetCls == null) {
                return false;
            }
            Object value = updateSheetCls.getMethod("hasActive").invoke(null);
            return Boolean.TRUE.equals(value);
        }

        private static Activity launchActivity() {
            try {
                Object instance = QuantaClient.field(
                    QuantaClient.cls("org.telegram.ui.LaunchActivity"), "instance");
                return instance instanceof Activity ? (Activity) instance : null;
            } catch (Throwable t) {
                return null;
            }
        }

        private static Boolean showOnUi(final JSONObject data, final String seenKey,
                final String iconJson) throws Exception {
            final CountDownLatch latch = new CountDownLatch(1);
            final boolean[] result = new boolean[1];
            QuantaClient.post(new Runnable() {
                public void run() {
                    try {
                        result[0] = show(data, seenKey, iconJson);
                    } catch (Throwable t) {
                        QuantaClient.e("[announcement] show failed: " + t);
                    } finally {
                        latch.countDown();
                    }
                }
            });
            if (!latch.await(2, TimeUnit.SECONDS)) {
                return null;
            }
            return Boolean.valueOf(result[0]);
        }

        private static boolean show(JSONObject data, final String seenKey, String iconJson)
                throws Exception {
            if (QuantaClient.truthy(QuantaClient.storeGet(seenKey)) || blocked()) {
                return false;
            }
            String buttonText = data.optString("buttonText", "").trim();
            final String buttonUrl = normalizeUrl(data.isNull("buttonUrl")
                ? null : data.optString("buttonUrl", ""));
            final boolean hasButton = buttonText.length() > 0 && buttonUrl.length() > 0;
            final String token = SheetCallbacks.nextToken();
            SheetCallbacks.registerJava(token,
                hasButton ? new Runnable() {
                    public void run() {
                        markSeen(seenKey);
                        HighlightsSheet.dismiss(token);
                        openUrl(buttonUrl);
                    }
                } : null,
                null,
                new Runnable() {
                    public void run() {
                        markSeen(seenKey);
                    }
                });
            JSONObject payload = new JSONObject();
            payload.put("token", token);
            payload.put("title", data.optString("title", "").trim());
            payload.put("subtitle", data.optString("body", "").trim());
            payload.put("rows", new JSONArray());
            payload.put("buttonText", hasButton ? buttonText : JSONObject.NULL);
            payload.put("button2Text", JSONObject.NULL);
            payload.put("hasRowClicks", false);
            payload.put("rowClickable", new JSONArray());
            payload.put("checkedIndex", -1);
            payload.put("customIcon", false);
            String iconMode = data.isNull("iconMode") ? null : data.optString("iconMode", null);
            payload.put("iconMode", iconMode == null || iconMode.length() == 0 ? "quanta" : iconMode);
            if (data.isNull("stickerPack")) {
                payload.put("stickerPack", JSONObject.NULL);
            } else {
                payload.put("stickerPack", data.opt("stickerPack"));
            }
            Object stickerIndex = data.opt("stickerIndex");
            payload.put("stickerIndex", stickerIndex instanceof Number
                ? ((Number) stickerIndex).intValue() : 0);
            payload.put("valueRows", false);
            payload.put("account", UserConfig.selectedAccount);
            mergeIcon(payload, iconJson);
            Object iconView = HighlightsSheet.show(payload.toString());
            if (iconView == null) {
                SheetCallbacks.unregister(token);
                return false;
            }
            QuantaClient.i("[sheet] highlights shown");
            return true;
        }

        private static void mergeIcon(JSONObject payload, String iconJson) {
            try {
                JSONObject icon = new JSONObject(iconJson == null ? "{}" : iconJson);
                Iterator<String> keys = icon.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    payload.put(key, icon.opt(key));
                }
            } catch (Throwable ignored) {
            }
        }

        private static void markSeen(String seenKey) {
            try {
                QuantaClient.storeSet(seenKey, Boolean.TRUE);
                Object raw = QuantaClient.storeGet("announcement_seen_index");
                java.util.ArrayList<String> keys = new java.util.ArrayList<String>();
                if (raw != null) {
                    for (String key : String.valueOf(raw).split("\n")) {
                        if (key.startsWith("announcement_seen_all_")
                                && !key.equals(seenKey)) keys.add(key);
                    }
                }
                keys.add(seenKey);
                int pruned = 0;
                while (keys.size() > 20) {
                    String old = keys.remove(0);
                    QuantaClient.storeSet(old, null);
                    pruned++;
                }
                StringBuilder index = new StringBuilder();
                for (String key : keys) {
                    if (index.length() > 0) index.append("\n");
                    index.append(key);
                }
                QuantaClient.storeSet("announcement_seen_index", index.toString());
                QuantaClient.i("[announcement] seen keys pruned=" + pruned
                    + " kept=" + keys.size());
            } catch (Throwable t) {
                QuantaClient.e("[announcement] mark seen failed: " + t);
            }
        }

        private static String normalizeUrl(String rawUrl) {
            String url = rawUrl == null ? "" : rawUrl.trim();
            if (url.startsWith("@")) {
                url = url.substring(1);
            }
            if (!url.contains("://")) {
                String head = url.split("/", 2)[0].toLowerCase();
                if (head.equals("t.me") || head.equals("telegram.me") || head.equals("telegram.dog")) {
                    return "https://" + url;
                }
                String stripped = url.replace("_", "").replace("/", "");
                if (stripped.matches("[A-Za-z0-9]+") && !url.contains(" ")
                        && !head.contains(".")) {
                    return "https://t.me/" + url;
                }
                return "";
            }
            String scheme = url.split(":", 2)[0].toLowerCase();
            return scheme.equals("http") || scheme.equals("https") || scheme.equals("tg")
                ? url : "";
        }

        private static void openUrl(String url) {
            try {
                Activity activity = launchActivity();
                if (activity == null) {
                    return;
                }
                String authority = "";
                if (url.contains("://")) {
                authority = url.split("://", 2)[1].split("/", 2)[0].toLowerCase();
                }
                boolean telegram = url.toLowerCase().startsWith("tg://")
                    || authority.equals("t.me") || authority.equals("telegram.me")
                    || authority.equals("telegram.dog") || authority.endsWith(".t.me")
                    || authority.endsWith(".telegram.me") || authority.endsWith(".telegram.dog");
                if (telegram) {
                    Browser.openUrl(activity, url);
                    return;
                }
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setData(Uri.parse(url));
                activity.startActivity(intent);
            } catch (Throwable t) {
                QuantaClient.e("[announcement] open url failed: " + t);
            }
        }
    }

    public static class Diagnostics {
        private static final String[] DEX_ORDER = {
            "runtime.dex", "chat-features.dex", "previews.dex",
            "bookmarks-privacy.dex", "menu.dex", "folders.dex", "plugins.dex",
            "permissions.dex", "gates.dex", "settings.dex", "hooks.dex",
            "extras.dex"
        };

        public static void init(String json) {
            QuantaClient.init(json);
        }

        private static String uptimeText() {
            try {
                String raw = QuantaClient.pythonString("nativeLoadedAt");
                long mins = (System.currentTimeMillis()
                    - (long) (Double.parseDouble(raw) * 1000)) / 60000;
                mins = Math.max(0, mins);
                return mins >= 60 ? (mins / 60) + "h " + (mins % 60) + "m"
                    : mins + "m";
            } catch (Throwable ignored) {
                return "unknown";
            }
        }

        private static JSONObject pythonJson(String name) {
            try {
                String raw = QuantaClient.pythonString(name);
                return raw == null ? new JSONObject() : new JSONObject(raw);
            } catch (Throwable ignored) {
                return new JSONObject();
            }
        }

        private static Set<String> loadedDexes() {
            Set<String> loaded = new HashSet<String>();
            loaded.add("core.dex");
            try {
                JSONArray names = new JSONArray(
                    QuantaClient.pythonString("nativeDexLoaded"));
                for (int i = 0; i < names.length(); i++) {
                    loaded.add(names.optString(i));
                }
            } catch (Throwable ignored) {
            }
            return loaded;
        }

        private static String engineError() {
            try {
                Class<?> cls = Class.forName(
                    "com.exteragram.messenger.plugins.PluginsController");
                Object controller = cls.getMethod("getInstance").invoke(null);
                Object plugins = QuantaClient.call(controller, "getPlugins",
                    new Class<?>[0]);
                Object plugin = ((Map<?, ?>) plugins).get("quanta");
                Object error = plugin == null ? "unknown"
                    : plugin.getClass().getMethod("getError").invoke(plugin);
                if (error == null) {
                    return "none";
                }
                if (error instanceof String) {
                    return (String) error;
                }
                Object message = error.getClass().getMethod("getMessage")
                    .invoke(error);
                return message == null ? String.valueOf(error)
                    : String.valueOf(message);
            } catch (Throwable ignored) {
                return "unknown";
            }
        }

        private static String hourMinute(double epochSeconds) {
            return new SimpleDateFormat("HH:mm", Locale.US)
                .format(new Date((long) (epochSeconds * 1000)));
        }

        public static String buildDiagnosticsReport() {
            QuantaClient.i("[diagnostics] build start bundled=true");
            try {
                List<String> lines = new ArrayList<String>();
                lines.add("Quanta! Diagnostics");
                Context ctx = QuantaClient.context();
                String pkg = ctx == null ? "unknown" : ctx.getPackageName();
                String app = "unknown";
                try {
                    PackageInfo info = ctx.getPackageManager()
                        .getPackageInfo(pkg, 0);
                    app = info.versionName + " (" + info.versionCode + ")";
                } catch (Throwable ignored) {
                }
                lines.add("App: " + pkg + " " + app);
                lines.add("Android: " + Build.VERSION.RELEASE + " (SDK "
                    + Build.VERSION.SDK_INT + ") " + Build.MANUFACTURER
                    + " " + Build.MODEL);
                try {
                    android.util.DisplayMetrics metrics =
                        ctx.getResources().getDisplayMetrics();
                    lines.add("Screen: " + metrics.widthPixels + "x"
                        + metrics.heightPixels + " @ " + metrics.densityDpi
                        + "dpi");
                    lines.add("Font scale: " + String.format(Locale.US, "%.2fx",
                        ctx.getResources().getConfiguration().fontScale));
                } catch (Throwable ignored) {
                }
                try {
                    boolean dark = (Boolean) Theme.class
                        .getMethod("isCurrentThemeDark").invoke(null);
                    boolean monet = false;
                    try {
                        monet = (Boolean) Theme.class
                            .getMethod("isCurrentThemeMonet").invoke(null);
                    } catch (Throwable ignored) {
                    }
                    lines.add("Theme: " + (dark ? "Dark" : "Light")
                        + (monet ? " + Monet" : ""));
                } catch (Throwable ignored) {
                }
                try {
                    Object controller = LocaleController.class
                        .getMethod("getInstance").invoke(null);
                    lines.add("Language: " + controller.getClass()
                        .getMethod("getCurrentLocale").invoke(controller)
                        + " (device " + Locale.getDefault() + ")");
                } catch (Throwable ignored) {
                    lines.add("Language: " + Locale.getDefault());
                }
                try {
                    ActivityManager manager = (ActivityManager) ctx
                        .getSystemService(Context.ACTIVITY_SERVICE);
                    ActivityManager.MemoryInfo info =
                        new ActivityManager.MemoryInfo();
                    manager.getMemoryInfo(info);
                    lines.add("RAM: " + String.format(Locale.US, "%.1f GB",
                        info.totalMem / (1024.0 * 1024 * 1024)));
                } catch (Throwable ignored) {
                }
                String[] branches = {"Stable", "Beta", "Canary", "Stable"};
                int branch = QuantaServerConfig.updateBranch();
                lines.add("Quanta: " + QuantaClient.version + " (build "
                    + QuantaClient.build + ") branch "
                    + (branch >= 0 && branch < branches.length
                        ? branches[branch] : branch)
                    + " up " + uptimeText());
                File dexDir = new File(new File(QuantaClient.filesDir, "quanta"),
                    "dex");
                JSONObject manifest = null;
                try {
                    File file = new File(dexDir, "manifest.json");
                    byte[] raw = new byte[(int) file.length()];
                    FileInputStream input = new FileInputStream(file);
                    int read = input.read(raw);
                    input.close();
                    manifest = new JSONObject(new String(raw, 0, read, "UTF-8"));
                } catch (Throwable ignored) {
                }
                String dexBuild = manifest == null ? ""
                    : manifest.optString("build", "");
                lines.add("Dex: " + (dexBuild.length() == 0 ? "unknown"
                    : dexBuild) + (QuantaClient.dex.equals(dexBuild) ? ""
                    : " (expected " + QuantaClient.dex + ")"));
                lines.add("Network: " + QuantaClient.networkState());
                String identity = QuantaServerConfig.quantaId();
                lines.add("Quanta ID: " + (identity == null
                    || identity.length() == 0 ? "unknown" : identity));
                Set<String> loaded = loadedDexes();
                List<String> missing = new ArrayList<String>();
                List<String> notLoaded = new ArrayList<String>();
                for (String name : DEX_ORDER) {
                    if (!new File(dexDir, name).isFile()) {
                        missing.add(name);
                    } else if (!loaded.contains(name)) {
                        notLoaded.add(name);
                    }
                }
                lines.add("Dexes missing: " + (missing.isEmpty() ? "none"
                    : join(missing)));
                lines.add("Dexes not loaded: " + (notLoaded.isEmpty() ? "none"
                    : join(notLoaded)));
                lines.add("Locales OTA: " + (new File(new File(
                    QuantaClient.filesDir, "quanta/locales"), "locales.dex")
                    .isFile() ? "present" : "absent (bundled strings)"));
                JSONObject hooks = pythonJson("nativeHookResults");
                int ok = 0;
                List<String> failed = new ArrayList<String>();
                java.util.Iterator<String> keys = hooks.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    if (hooks.optBoolean(key)) {
                        ok++;
                    } else {
                        failed.add(key);
                    }
                }
                Collections.sort(failed);
                lines.add("Method hooks: " + ok + "/" + hooks.length()
                    + " installed" + (failed.isEmpty() ? ""
                    : "\n  failed: " + join(failed)));
                Map<String, Long> fires = QuantaDexLoader.hookFireCounts();
                if (!fires.isEmpty()) {
                    List<String> names = new ArrayList<String>(fires.keySet());
                    Collections.sort(names);
                    StringBuilder text = new StringBuilder("Hook fires:");
                    for (String name : names) {
                        text.append("\n  ").append(name).append(": ")
                            .append(fires.get(name));
                    }
                    lines.add(text.toString());
                }
                lines.add("Engine error: " + engineError());
                JSONObject logData = pythonJson("nativeLogData");
                JSONArray crashes = logData.optJSONArray("crashes");
                JSONArray errors = logData.optJSONArray("error_lines");
                if (errors == null) {
                    errors = logData.optJSONArray("errors");
                }
                if (crashes != null && crashes.length() > 0) {
                    lines.add("Hook crashes: " + crashes.length());
                    for (int i = Math.max(0, crashes.length() - 3);
                            i < crashes.length(); i++) {
                        JSONObject rec = crashes.optJSONObject(i);
                        lines.add("  " + hourMinute(rec.optDouble("time"))
                            + " " + rec.optString("label") + ": "
                            + rec.optString("exc"));
                    }
                } else {
                    lines.add("Hook crashes: none");
                }
                if (errors != null && errors.length() > 0) {
                    lines.add("Recent errors:");
                    for (int i = Math.max(0, errors.length() - 5);
                            i < errors.length(); i++) {
                        JSONArray row = errors.optJSONArray(i);
                        lines.add("  " + hourMinute(row.optDouble(0)) + " "
                            + row.optString(1));
                    }
                } else {
                    lines.add("Recent errors: none");
                }
                Runtime runtime = Runtime.getRuntime();
                lines.add("Memory: "
                    + (runtime.totalMemory() - runtime.freeMemory()) / 1048576
                    + "/" + runtime.totalMemory() / 1048576 + " MB heap");
                String report = joinLines(lines);
                QuantaClient.i("[diagnostics] build ok bundled=true chars="
                    + report.length());
                return report;
            } catch (Throwable t) {
                QuantaClient.e("[diagnostics] build failed bundled=true: " + t);
                return "Quanta! Diagnostics\nQuanta: " + QuantaClient.version
                    + " (build " + QuantaClient.build + ")\nDex: "
                    + QuantaClient.dex + "\nDiagnostics error: " + t;
            }
        }

        private static String join(List<String> parts) {
            StringBuilder out = new StringBuilder();
            for (String part : parts) {
                if (out.length() > 0) {
                    out.append(", ");
                }
                out.append(part);
            }
            return out.toString();
        }

        private static String joinLines(List<String> parts) {
            StringBuilder out = new StringBuilder();
            for (String part : parts) {
                if (out.length() > 0) {
                    out.append("\n");
                }
                out.append(part);
            }
            return out.toString();
        }
    }

    public static class LogViewer {
        static final int CHUNK_BYTES = 8192;
        static final int TAIL_BYTES = 512 * 1024;
        static final int TAIL_LINES = 2000;
        static final String TITLE = "logs.txt";
        private static final java.util.concurrent.atomic.AtomicBoolean viewRunning =
            new java.util.concurrent.atomic.AtomicBoolean();

        public static void init(String json) {
            QuantaClient.init(json);
        }

        static File logFile() {
            if (QuantaClient.filesDir == null || QuantaClient.filesDir.length() == 0) {
                return null;
            }
            return new File(new File(QuantaClient.filesDir, "quanta"), "logs.txt");
        }

        static File sendableCopy(Context context, File file) throws Exception {
            File dir = context == null ? null : context.getExternalCacheDir();
            if (dir == null) {
                throw new IllegalStateException("no external cache dir");
            }
            File copy = new File(dir, "QuantaLogs.log");
            try (FileInputStream input = new FileInputStream(file);
                    FileOutputStream output = new FileOutputStream(copy)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = input.read(buffer)) > 0) {
                    output.write(buffer, 0, read);
                }
            }
            QuantaClient.i("[logviewer] sendable copy path=" + copy.getPath()
                + " size=" + copy.length());
            return copy;
        }

        static boolean isErrorLine(String line) {
            return line.contains("[ERROR]") || line.contains("[CRASH]");
        }

        static List<String> readTailLines(File file) {
            List<String> lines = new ArrayList<String>();
            try {
                if (file == null || !file.exists() || file.length() == 0) {
                    return lines;
                }
                long length = file.length();
                long start = length > TAIL_BYTES ? length - TAIL_BYTES : 0;
                RandomAccessFile input = new RandomAccessFile(file, "r");
                input.seek(start);
                byte[] bytes = new byte[(int) (length - start)];
                input.readFully(bytes);
                input.close();
                String text = new String(bytes, "UTF-8");
                if (start > 0) {
                    int cut = text.indexOf('\n');
                    text = cut < 0 ? "" : text.substring(cut + 1);
                }
                if (text.length() > 0) {
                    for (String line : text.split("\n")) {
                        lines.add(line);
                    }
                }
                if (lines.size() > TAIL_LINES) {
                    lines = new ArrayList<String>(lines.subList(
                        lines.size() - TAIL_LINES, lines.size()));
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaLogViewer", "readTailLines: caught Throwable", ignored);
            }
            return lines;
        }

        static List<String> readLines() {
            File file = logFile();
            if (file != null) {
                try {
                    if (file.exists() && file.length() > 0) {
                        return readTailLines(file);
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaLogViewer", "readLines: caught Throwable", ignored);
                }
            }
            try {
                String raw = QuantaClient.pythonString("nativeLogLines");
                List<String> lines = new ArrayList<String>();
                if (raw != null && raw.length() > 0) {
                    for (String line : raw.split("\n")) {
                        lines.add(line);
                    }
                }
                return lines;
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaLogViewer", "readLines: caught Throwable", ignored);
            }
            return new ArrayList<String>();
        }

        static boolean isLogEntryStart(String line) {
            return line.length() > 12 && line.charAt(2) == ':'
                && line.charAt(5) == ':' && line.charAt(8) == ' '
                && line.charAt(9) == '[';
        }

        static List<String> newestFirst(List<String> lines) {
            List<List<String>> entries = new ArrayList<List<String>>();
            for (String line : lines) {
                if (entries.isEmpty() || isLogEntryStart(line)) {
                    entries.add(new ArrayList<String>());
                }
                entries.get(entries.size() - 1).add(line);
            }
            List<String> out = new ArrayList<String>(lines.size());
            for (int i = entries.size() - 1; i >= 0; i--) {
                out.addAll(entries.get(i));
            }
            return out;
        }

        static class Chunk {
            boolean error;
            String text;

            Chunk(boolean error, String text) {
                this.error = error;
                this.text = text;
            }
        }

        static List<Chunk> chunkLines(List<String> lines) {
            List<Chunk> chunks = new ArrayList<Chunk>();
            List<String> current = new ArrayList<String>();
            int currentBytes = 0;
            boolean currentError = false;
            for (String line : lines) {
                boolean error = isErrorLine(line);
                int size;
                try {
                    size = line.getBytes("UTF-8").length + 1;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaLogViewer", "chunkLines: caught Throwable", t);
                    size = line.length() + 1;
                }
                if (!current.isEmpty() && (error != currentError || currentBytes + size > CHUNK_BYTES)) {
                    chunks.add(new Chunk(currentError, joinLines(current)));
                    current = new ArrayList<String>();
                    currentBytes = 0;
                }
                current.add(line);
                currentBytes += size;
                currentError = error;
            }
            if (!current.isEmpty()) {
                chunks.add(new Chunk(currentError, joinLines(current)));
            }
            return chunks;
        }

        static String joinLines(List<String> parts) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) out.append("\n");
                out.append(parts.get(i));
            }
            return out.toString();
        }

        static TL_iv.textPlain plain(String text) {
            TL_iv.textPlain node = new TL_iv.textPlain();
            node.text = text;
            return node;
        }

        static TL_iv.textBold bold(String text) {
            TL_iv.textBold node = new TL_iv.textBold();
            node.text = plain(text);
            return node;
        }

        static TL_iv.pageBlockPreformatted preformatted(String text) {
            TL_iv.pageBlockPreformatted block = new TL_iv.pageBlockPreformatted();
            block.text = plain(text);
            block.language = "";
            return block;
        }

        static TL_iv.pageBlockParagraph errorParagraph(String text) {
            TL_iv.pageBlockParagraph block = new TL_iv.pageBlockParagraph();
            block.text = bold(text);
            return block;
        }

        static TLGen_WebPage_webPage buildPage(List<Chunk> chunks, String title) {
            TLGen_Page_page page = new TLGen_Page_page();
            page.url = title;
            for (Chunk chunk : chunks) {
                if (chunk.error) {
                    page.blocks.add(errorParagraph(chunk.text));
                } else {
                    page.blocks.add(preformatted(chunk.text));
                }
            }
            TLGen_WebPage_webPage webpage = new TLGen_WebPage_webPage();
            webpage.url = title;
            webpage.site_name = title;
            webpage.title = title;
            webpage.type = "article";
            webpage.cached_page = page;
            return webpage;
        }

        static boolean openPage(Object webpage, Object activity) {
            try {
                Object fragment = null;
                if (activity != null) {
                    try {
                        Object layout = activity.getClass().getMethod("getActionBarLayout")
                            .invoke(activity);
                        if (layout != null) {
                            fragment = layout.getClass().getMethod("getLastFragment")
                                .invoke(layout);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaLogViewer", "openPage: caught Throwable", ignored);
                    }
                }
                if (fragment == null) {
                    Class<?> launchClass = Class.forName("org.telegram.ui.LaunchActivity");
                    fragment = launchClass.getMethod("getLastFragment").invoke(null);
                }
                if (fragment == null) {
                    return false;
                }
                Object viewer = fragment.getClass().getMethod("createArticleViewer", boolean.class)
                    .invoke(fragment, false);
                if (viewer == null) {
                    return false;
                }
                viewer.getClass().getMethod("open", TLGen_WebPage_webPage.class, String.class)
                    .invoke(viewer, webpage, "");
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaLogViewer", "openPage: caught Throwable", t);
                QuantaClient.e("[logviewer] open article page failed: " + t);
                return false;
            }
        }

        public static void viewLogs(Object activity) {
            viewPage(null, TITLE, QuantaStrings.LOG_NO_LOGS, "No logs recorded yet.",
                activity, "viewLogs", "[logviewer] view logs failed: ");
        }

        public static void viewTextFile(String path, String title, Object activity) {
            viewPage(path, title, QuantaStrings.LOG_EMPTY_FILE, "Empty file.",
                activity, "viewTextFile", "[logviewer] view file failed: ");
        }

        private static void viewPage(final String path, final String title, final int emptyKey,
                final String emptyText, final Object activity, final String logName,
                final String failText) {
            if (!viewRunning.compareAndSet(false, true)) {
                QuantaClient.i("[logviewer] view ignored: already running");
                return;
            }
            final Object[] loading = QuantaClient.showLoading(
                activity instanceof Context ? (Context) activity : null, "log viewer");
            QuantaClient.newThread(new Runnable() {
                public void run() {
                    try {
                        List<String> lines;
                        if (path == null) {
                            lines = newestFirst(readLines());
                            QuantaClient.i("[logviewer] view logs newest first lines="
                                + lines.size());
                        } else {
                            File file = new File(path);
                            if (!file.exists()) {
                                viewRunning.set(false);
                                QuantaClient.e(failText + "file not found: " + path);
                                QuantaClient.dismissLoading(loading, "log viewer", null);
                                return;
                            }
                            lines = readTailLines(file);
                        }
                        List<Chunk> chunks = lines.isEmpty()
                            ? new ArrayList<Chunk>() : chunkLines(lines);
                        if (chunks.isEmpty()) {
                            chunks.add(new Chunk(false, QuantaDexLoader.str(
                                emptyKey, emptyText)));
                        }
                        final TLGen_WebPage_webPage page = buildPage(chunks, title);
                        viewRunning.set(false);
                        QuantaClient.dismissLoading(loading, "log viewer",
                            new Runnable() {
                                public void run() {
                                    openPage(page, activity);
                                }
                            });
                    } catch (Throwable t) {
                        viewRunning.set(false);
                        com.quanta.core.QuantaLog.e("QuantaLogViewer", logName + ": caught Throwable", t);
                        QuantaClient.e(failText + t);
                        QuantaClient.dismissLoading(loading, "log viewer", null);
                    }
                }
            }).start();
        }

        public static void viewTextFile(String path, String title) {
            viewTextFile(path, title, null);
        }

        public static boolean clearLogs() {
            try {
                QuantaClient.python("nativeClearLogs");
                QuantaClient.i("[logviewer] logs cleared");
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaLogViewer", "clearLogs: caught Throwable", t);
                QuantaClient.e("[logviewer] clear logs failed: " + t);
                return false;
            }
        }

        public static void shareLogs() {
            try {
                File file = logFile();
                QuantaClient.i("[logviewer] share logs tap");
                if (file == null || !file.exists()) {
                    QuantaClient.e("[logviewer] share logs failed: no log file");
                    return;
                }
                shareFile(file);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaLogViewer", "shareLogs: caught Throwable", t);
                QuantaClient.e("[logviewer] share logs failed: " + t);
            }
        }

        static Uri contentUri(Context context, File file) {
            try {
                Class<?> provider = Class.forName(
                    "androidx.core.content.FileProvider");
                Object uri = provider.getMethod("getUriForFile", Context.class,
                    String.class, File.class).invoke(null, context,
                    context.getPackageName() + ".provider", file);
                if (uri instanceof Uri) {
                    return (Uri) uri;
                }
            } catch (Throwable t) {
                QuantaClient.e("[logviewer] content uri failed, file uri fallback: " + t);
            }
            return Uri.fromFile(file);
        }

        public static void shareFile(final File file) {
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    try {
                        Context context = QuantaClient.context();
                        if (context == null) {
                            return;
                        }
                        Class<?> launchClass =
                            Class.forName("org.telegram.ui.LaunchActivity");
                        Intent intent = new Intent(context, launchClass);
                        intent.setAction(Intent.ACTION_SEND);
                        String name = file.getName().toLowerCase();
                        intent.setType(name.endsWith(".txt") || name.endsWith(".log")
                            ? "text/plain" : "application/octet-stream");
                        File sendFile = file.getPath().contains("/data/")
                            ? sendableCopy(context, file) : file;
                        Uri uri = contentUri(context, sendFile);
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.setClipData(android.content.ClipData.newRawUri(
                            sendFile.getName(), uri));
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(intent);
                        QuantaClient.i("[logviewer] share opened file="
                            + sendFile.getName() + " uri=" + uri.getScheme()
                            + " type=" + intent.getType());
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaLogViewer", "run: caught Throwable", t);
                        QuantaClient.e("settings_tools: failed to open share sheet: " + t);
                    }
                }
            });
        }
    }

    public static class CrashReportSheet {
        private static final AtomicInteger crashGeneration = new AtomicInteger(0);
        private static final int REQUEST_PICK_SCREENSHOT = 9401;

        private static BottomSheet activeSheet;

        private final String token;
        private final String endpoint;
        private final String errorLine;
        private final String diagnostics;
        private final String fullLog;
        private final String build;
        private final String version;
        private final String title;
        private final String subtitle;
        private final String errorLabelText;
        private final String inputHint;
        private final boolean manual;
        private final String addInfoCode;
        private final String sendText;
        private final String closeText;
        private final String sendingText;
        private final boolean showBotStart;
        private final String botStartLabel;
        private final String botStartNote;
        private final String attachLabel;
        private final String removeLabel;
        private final String invalidLabel;
        private final String rateLimitHour;
        private final String rateLimitGap;
        private BaseFragment fragment;
        private LinearLayout attachRow;
        private LinearLayout attachedRow;
        private BackupImageView previewView;
        private String attachedPath;
        private boolean reportSent;
        private final int pickerEventId;
        private final NotificationCenter.NotificationCenterDelegate pickerObserver =
            new NotificationCenter.NotificationCenterDelegate() {
                @Override
                public void didReceivedNotification(int id, int account, Object... args) {
                    if (id != pickerEventId || args == null
                            || args.length < 3 || !(args[0] instanceof Integer)
                            || (Integer) args[0] != REQUEST_PICK_SCREENSHOT) {
                        return;
                    }
                    NotificationCenter.getGlobalInstance().removeObserver(this,
                        pickerEventId);
                    if (!(args[1] instanceof Integer)
                            || (Integer) args[1] != Activity.RESULT_OK
                            || !(args[2] instanceof Intent)) {
                        return;
                    }
                    Uri uri = ((Intent) args[2]).getData();
                    if (uri != null) {
                        copyPickedImage(uri);
                    }
                }
            };
        private BottomSheet sheet;
        private boolean dismissLocked;
        private EditText input;
        private CheckBox2 botStartBox;
        private TextView sendButton;
        private TextView failView;
        private boolean sending;

        private CrashReportSheet(JSONObject json) {
            token = json.optString("token", "");
            endpoint = json.optString("endpoint", "");
            errorLine = json.optString("errorLine", "");
            diagnostics = json.optString("diagnostics", "");
            fullLog = json.optString("fullLog", "");
            build = json.optString("build", "");
            version = json.optString("version", "");
            title = json.optString("title", "Quanta! hit a problem");
            subtitle = json.optString("subtitle", "Quanta! caught a crash or error in its own logs. Tell us what happened and it goes straight to the developer.");
            errorLabelText = json.optString("errorLabel", "Error from logs");
            inputHint = json.optString("inputHint", "What were you doing when this happened? (optional)");
            manual = json.optBoolean("manual", false);
            addInfoCode = json.optString("addInfoCode", "");
            sendText = json.optString("send", "Send bug report");
            closeText = json.optString("close", "Close");
            sendingText = json.optString("sending", "Sending...");
            showBotStart = json.optBoolean("showBotStart", false);
            botStartLabel = json.optString("botStartLabel", "Let the bot message me back");
            botStartNote = json.optString("botStartNote", "* Sends /start to @QuantaHelperbot once and deletes it, so the bot can send updates about your report.");
            attachLabel = json.optString("attachLabel", "Attach screenshot");
            removeLabel = json.optString("removeLabel", "Remove");
            invalidLabel = json.optString("invalidLabel", "That file is not a JPG or PNG image");
            rateLimitHour = json.optString("rateLimitHour", "You already sent 5 reports in an hour. You can send again after 1 hour.");
            rateLimitGap = json.optString("rateLimitGap", "You just sent a report. Please wait a few minutes before sending another one.");
            pickerEventId = activityResultEvent();
        }

        private static int activityResultEvent() {
            try {
                return NotificationCenter.class.getField("onActivityResultReceived").getInt(null);
            } catch (Throwable ignored) {
                return -1;
            }
        }

        public static boolean isShowing() {
            return activeSheet != null;
        }

        public static void clear() {
            int gen = crashGeneration.incrementAndGet();
            BottomSheet sheet = activeSheet;
            activeSheet = null;
            if (sheet != null) {
                QuantaClient.postTeardown(new Runnable() {
                    @Override public void run() {
                        try {
                            sheet.setDelegate(null);
                            sheet.dismiss();
                        } catch (Throwable t) {
                            QuantaClient.e("[crashreport] clear dismiss failed: " + t);
                        }
                    }
                });
            }
            QuantaClient.i("[memory] crash sheet cleared=" + (sheet != null)
                + " gen=" + gen);
        }

        public static void show(String jsonText) {
            showDeferred(jsonText, 0, crashGeneration.get(),
                QuantaClient.lifecycleGeneration());
        }

        private static void showDeferred(String jsonText, int tries,
                int gen, int clientGen) {
            if (gen != crashGeneration.get()
                    || !QuantaClient.lifecycleCurrent(clientGen)) {
                QuantaClient.i("[crashreport] show stale skipped");
                return;
            }
            if (isShowing()) {
                return;
            }
            try {
                BaseFragment fragment = SheetUi.lastFragment();
                if (fragment == null) {
                    return;
                }
                if (dialogOpen(fragment)) {
                    if (tries < 15) {
                        QuantaClient.postDelayed(() -> showDeferred(jsonText, tries + 1, gen, clientGen), 2000);
                    } else {
                        dismissPython(jsonText);
                    }
                    return;
                }
                if (gen != crashGeneration.get()
                        || !QuantaClient.lifecycleCurrent(clientGen)) return;
                CrashReportSheet report = new CrashReportSheet(new JSONObject(jsonText));
                report.showSheet(fragment);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCrashReportSheet", "show: caught Throwable", t);
                SheetUi.log("ERROR", "[crashreport] sheet failed: " + t);
            }
        }

        private static boolean dialogOpen(BaseFragment fragment) {
            try {
                java.lang.reflect.Field field = fragment.getClass().getField("visibleDialog");
                Object dialog = field.get(fragment);
                return dialog instanceof android.app.Dialog && ((android.app.Dialog) dialog).isShowing();
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static void dismissPython(String jsonText) {
            try {
                String token = new JSONObject(jsonText).optString("token", "");
                if (!token.isEmpty()) {
                    SheetUi.pythonAction(token, "dismiss", "");
                }
            } catch (Throwable ignored) {
            }
        }

        private void showSheet(BaseFragment fragment) {
            this.fragment = fragment;
            Context context = fragment.getContext();
            BottomSheet bottomSheet = new BottomSheet(context, true, fragment.getResourceProvider());
            bottomSheet.setApplyBottomPadding(false);
            bottomSheet.setApplyTopPadding(false);
            bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray));
            if (!manual) {
                dismissLocked = true;
                bottomSheet.setCanDismissWithSwipe(false);
                bottomSheet.setCanDismissWithTouchOutside(false);
                bottomSheet.setCancelable(false);
                bottomSheet.setCanceledOnTouchOutside(false);
                try {
                    bottomSheet.setDelegate(
                        new BottomSheet.BottomSheetDelegateInterface() {
                            public void onOpenAnimationStart() {
                            }

                            public void onOpenAnimationEnd() {
                            }

                            public boolean canDismiss() {
                                if (dismissLocked) {
                                    QuantaClient.i("[crashreport] auto sheet"
                                        + " dismiss attempt blocked");
                                }
                                return !dismissLocked;
                            }
                        });
                } catch (Throwable t) {
                    QuantaClient.e("[crashreport] auto sheet guard"
                        + " install failed: " + t);
                }
                QuantaClient.i("[crashreport] auto sheet locked"
                    + " non-closable spring=nestedScroll");
            }
            sheet = bottomSheet;
            FrameLayout root = new FrameLayout(context);
            root.setBackground(SheetUi.sheetBackground(
                Theme.getColor(Theme.key_windowBackgroundGray)));
            NestedScrollView scrollView = new NestedScrollView(context);
            root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0));
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            scrollView.addView(content, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));
            SheetUi.addHandle(context, content, 14);
            TextView titleView = SheetUi.text(context, 20,
                Theme.getColor(Theme.key_dialogTextBlack), true, Gravity.CENTER);
            titleView.setText(title);
            content.addView(titleView, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 16, 16, 0));
            TextView subtitleView = SheetUi.text(context, 13,
                Theme.getColor(Theme.key_dialogTextGray3), false, Gravity.CENTER);
            subtitleView.setText(subtitle);
            content.addView(subtitleView, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 4, 16, 0));
            TextView errorLabel = SheetUi.text(context, 13,
                Theme.getColor(Theme.key_dialogTextGray3), true, Gravity.LEFT);
            errorLabel.setText(errorLabelText);
            content.addView(errorLabel, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 16, 16, 16, 0));
            LinearLayout errorCard = new LinearLayout(context);
            errorCard.setOrientation(LinearLayout.VERTICAL);
            errorCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14),
                Theme.getColor(Theme.key_windowBackgroundWhite)));
            errorCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            content.addView(errorCard, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 8, 16, 0));
            TextView errorView = SheetUi.text(context, 13,
                Theme.getColor(Theme.key_dialogTextBlack), false, Gravity.LEFT);
            errorView.setTypeface(Typeface.MONOSPACE);
            errorView.setText(errorLine);
            errorView.setMaxLines(4);
            errorView.setEllipsize(TextUtils.TruncateAt.END);
            errorCard.addView(errorView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0));
            input = new EditText(context);
            input.setHint(inputHint);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setMinLines(3);
            input.setMaxLines(6);
            input.setHorizontallyScrolling(false);
            input.setTextSize(15);
            input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            input.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
            input.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14),
                Theme.getColor(Theme.key_windowBackgroundWhite)));
            input.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            content.addView(input, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 12, 16, 0));
            if (manual) {
                attachRow = new LinearLayout(context);
                attachRow.setOrientation(LinearLayout.HORIZONTAL);
                attachRow.setGravity(Gravity.CENTER);
                attachRow.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14),
                    Theme.getColor(Theme.key_windowBackgroundWhite)));
                TextView attachLabelView = SheetUi.text(context, 15,
                    Theme.getColor(Theme.key_dialogTextBlack), false, Gravity.CENTER);
                attachLabelView.setText(attachLabel);
                attachRow.addView(attachLabelView, LayoutHelper.createLinear(-2, -2,
                    Gravity.CENTER, 0, 0, 0, 0));
                attachRow.setClickable(true);
                attachRow.setOnClickListener(v -> openPicker());
                content.addView(attachRow, LayoutHelper.createLinear(-1, 48,
                    Gravity.TOP, 16, 12, 16, 0));
                attachedRow = new LinearLayout(context);
                attachedRow.setOrientation(LinearLayout.HORIZONTAL);
                attachedRow.setGravity(Gravity.CENTER_VERTICAL);
                attachedRow.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14),
                    Theme.getColor(Theme.key_windowBackgroundWhite)));
                attachedRow.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(6),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(6));
                previewView = new BackupImageView(context);
                previewView.setRoundRadius(AndroidUtilities.dp(12));
                attachedRow.addView(previewView, LayoutHelper.createLinear(36,
                    36, Gravity.LEFT | Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                View spacer = new View(context);
                attachedRow.addView(spacer, LayoutHelper.createLinear(0, -2, 1.0f,
                    Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                TextView removeView = SheetUi.text(context, 14,
                    Theme.getColor(Theme.key_text_RedRegular), false, Gravity.RIGHT);
                removeView.setText(removeLabel);
                removeView.setClickable(true);
                removeView.setOnClickListener(v -> clearAttachment());
                attachedRow.addView(removeView, LayoutHelper.createLinear(-2, -2,
                    Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                attachedRow.setVisibility(View.GONE);
                content.addView(attachedRow, LayoutHelper.createLinear(-1, 48,
                    Gravity.TOP, 16, 12, 16, 0));
            }
            if (showBotStart) {
                LinearLayout botStartRow = new LinearLayout(context);
                botStartRow.setOrientation(LinearLayout.HORIZONTAL);
                botStartRow.setGravity(Gravity.CENTER_VERTICAL);
                botStartRow.setClickable(true);
                TextView botStartLabelView = SheetUi.text(context, 15,
                    Theme.getColor(Theme.key_dialogTextBlack), false, Gravity.LEFT | Gravity.CENTER_VERTICAL);
                botStartLabelView.setText(botStartLabel);
                botStartRow.addView(botStartLabelView,
                    new LinearLayout.LayoutParams(0, -1, 1f));
                botStartBox = new CheckBox2(context, 21, fragment.getResourceProvider());
                botStartBox.setColor(Theme.key_dialogRoundCheckBox,
                    Theme.key_checkboxDisabled, Theme.key_dialogRoundCheckBoxCheck);
                botStartBox.setDrawUnchecked(true);
                botStartBox.setDrawBackgroundAsArc(10);
                botStartBox.setChecked(true, false);
                botStartRow.addView(botStartBox,
                    new LinearLayout.LayoutParams(AndroidUtilities.dp(24), AndroidUtilities.dp(24)));
                botStartRow.setOnClickListener(v -> botStartBox.setChecked(!botStartBox.isChecked(), true));
                content.addView(botStartRow, LayoutHelper.createLinear(-1, 44,
                    Gravity.TOP, 16, 8, 16, 0));
                TextView botStartNoteView = SheetUi.text(context, 13,
                    Theme.getColor(Theme.key_dialogTextGray3), false, Gravity.LEFT);
                botStartNoteView.setText(botStartNote);
                content.addView(botStartNoteView, LayoutHelper.createLinear(-1, -2,
                    Gravity.TOP, 16, 4, 16, 0));
            }
            failView = SheetUi.text(context, 13,
                Theme.getColor(Theme.key_text_RedRegular), false, Gravity.CENTER);
            failView.setVisibility(View.GONE);
            content.addView(failView, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 8, 16, 0));
            content.setPadding(0, 0, 0, AndroidUtilities.dp(manual ? 102 : 164));
            LinearLayout footer = SheetUi.footer(context, LinearLayout.VERTICAL,
                Theme.getColor(Theme.key_windowBackgroundGray));
            root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));
            sendButton = SheetUi.primaryButton(context, sendText);
            sendButton.setOnClickListener(v -> onSend());
            if (manual) {
                sendButton.setEnabled(false);
                sendButton.setAlpha(0.5f);
                input.addTextChangedListener(new android.text.TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                    }

                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {
                    }

                    @Override
                    public void afterTextChanged(android.text.Editable s) {
                        boolean filled = s != null && s.toString().trim().length() > 0;
                        sendButton.setEnabled(filled);
                        sendButton.setAlpha(filled ? 1.0f : 0.5f);
                    }
                });
            }
            footer.addView(sendButton, LayoutHelper.createLinear(-1, 50,
                Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            if (!manual) {
                TextView closeButton = SheetUi.text(context, 16,
                    Theme.getColor(Theme.key_dialogTextBlack), true,
                    Gravity.CENTER);
                closeButton.setText(closeText);
                closeButton.setBackground(Theme.createRoundRectDrawable(
                    AndroidUtilities.dp(25),
                    Theme.getColor(Theme.key_windowBackgroundWhite)));
                closeButton.setClickable(true);
                closeButton.setOnClickListener(v -> onClose());
                footer.addView(closeButton, LayoutHelper.createLinear(-1, 50,
                    Gravity.CENTER_VERTICAL, 0, 8, 0, 0));
            }
            bottomSheet.setOnDismissListener(dialog -> {
                if (activeSheet == bottomSheet) activeSheet = null;
                NotificationCenter.getGlobalInstance().removeObserver(pickerObserver,
                    pickerEventId);
                if (attachedPath != null && !reportSent) {
                    deleteAttachmentFile();
                }
                if (sending) {
                    QuantaClient.i("[crashreport] sheet closed, send continues background");
                } else {
                    SheetUi.pythonAction(token, "dismiss", "");
                }
            });
            bottomSheet.setCustomView(root);
            activeSheet = bottomSheet;
            bottomSheet.show();
            if (!manual) {
                bottomSheet.setAllowNestedScroll(true);
            }
        }

        private void onClose() {
            QuantaClient.i("[crashreport] auto sheet close tap");
            dismissLocked = false;
            try {
                if (sheet != null) sheet.dismiss();
                QuantaClient.i("[crashreport] auto sheet close ok");
            } catch (Throwable t) {
                QuantaClient.e("[crashreport] auto sheet close failed: " + t);
            }
        }

        private void onSend() {
            if (sending) {
                return;
            }
            final String description = input.getText() == null ? "" : input.getText().toString();
            if (manual && description.trim().length() == 0) {
                return;
            }
            QuantaClient.i("[crashreport] send tap manual=" + manual
                + " locked=" + dismissLocked);
            sending = true;
            reportSent = true;
            dismissLocked = false;
            final String identity = QuantaServerConfig.quantaId();
            final boolean botStart = botStartBox != null && botStartBox.isChecked();
            Thread thread = QuantaClient.newThread(() -> sendReport(description, identity, botStart));
            thread.setDaemon(true);
            thread.start();
            long closeStart = System.currentTimeMillis();
            if (sheet != null) {
                sheet.dismiss();
            }
            QuantaClient.i("[crashreport] sheet close_ms="
                + (System.currentTimeMillis() - closeStart));
        }

        private void sendReport(String description, String identity,
                boolean botStart) {
            try {
                JSONObject body = new JSONObject();
                if (identity != null && identity.length() > 0) {
                    body.put("qnt_code", identity);
                }
                body.put("description", description);
                body.put("error_line", errorLine);
                body.put("diagnostics", diagnostics);
                body.put("manual", manual);
                if (addInfoCode.length() > 0) {
                    body.put("append_to", addInfoCode);
                    QuantaClient.i("[viewreports] add info submit code="
                        + addInfoCode);
                }
                if (fullLog != null && fullLog.length() > 0) {
                    body.put("full_log", fullLog);
                }
                body.put("build", build);
                body.put("version", version);
                QuantaClient.i("[crashreport] send start identity="
                    + (identity == null || identity.length() == 0
                        ? "none" : "present")
                    + " manual=" + manual);
                long sendStart = System.currentTimeMillis();
                String posted = null;
                for (int attempt = 0; attempt < 2; attempt++) {
                    try {
                        posted = postReport(body);
                        break;
                    } catch (java.net.SocketTimeoutException timeout) {
                        if (attempt == 1) {
                            throw timeout;
                        }
                    }
                }
                String[] postedParts = posted == null
                    ? new String[]{"", "", "0"} : posted.split("\n", -1);
                final String sentId = postedParts.length > 0 ? postedParts[0] : "";
                String linkToken = postedParts.length > 1 ? postedParts[1] : "";
                boolean duplicate = postedParts.length > 2
                    && "1".equals(postedParts[2]);
                String serverMs = postedParts.length > 3 ? postedParts[3] : "?";
                long postMs = System.currentTimeMillis() - sendStart;
                if (linkToken.length() > 0) {
                    final String bindToken = linkToken;
                    Thread bindThread = QuantaClient.newThread(() ->
                        BotStart.inlineBind(UserConfig.selectedAccount, bindToken));
                    bindThread.setDaemon(true);
                    bindThread.start();
                } else {
                    QuantaClient.w("[inlinebind] skipped no token bug=" + sentId);
                }
                if (duplicate) {
                    QuantaClient.i("[crashreport] duplicate already reported bug="
                        + sentId);
                }
                final String sentValue = sentId + "\n"
                    + (botStart ? "1" : "0")
                    + "\n" + (attachedPath == null ? "" : attachedPath);
                QuantaClient.i("[crashreport] send ok bug=" + sentId
                    + " post_ms=" + postMs + " server_ms=" + serverMs);
                SheetUi.pythonAction(token, "sent", sentValue);
                QuantaClient.i("[crashreport] bulletin_ms="
                    + (System.currentTimeMillis() - sendStart));
            } catch (Throwable t) {
                String msg = t.getMessage() == null ? "" : t.getMessage();
                boolean rateLimited = msg.startsWith("rate_limited:");
                final String reason = rateLimited ? msg.substring(13)
                    : msg.length() == 0 ? "send failed" : msg;
                if (rateLimited) {
                    QuantaClient.i("[crashreport] send rate-limited: " + reason);
                } else {
                    com.quanta.core.QuantaLog.e("QuantaCrashReportSheet",
                        "sendReport: caught Throwable", t);
                    QuantaClient.e("[crashreport] send failed: " + reason);
                }
                deleteAttachmentFile();
                QuantaClient.post(() ->
                    SheetUi.pythonAction(token, "failed", reason));
            }
        }

        private void openPicker() {
            try {
                if (pickerEventId < 0) {
                    com.quanta.core.QuantaLog.e("QuantaCrashReportSheet",
                        "openPicker: no activity-result event", null);
                    return;
                }
                if (fragment == null || fragment.getParentActivity() == null) {
                    return;
                }
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png"});
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                NotificationCenter.getGlobalInstance().addObserver(pickerObserver,
                    pickerEventId);
                fragment.startActivityForResult(intent, REQUEST_PICK_SCREENSHOT);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCrashReportSheet", "openPicker: caught Throwable", t);
                NotificationCenter.getGlobalInstance().removeObserver(pickerObserver,
                    pickerEventId);
            }
        }

        private void copyPickedImage(Uri uri) {
            Thread thread = QuantaClient.newThread(() -> {
                try {
                    Context context = fragment == null ? null : fragment.getContext();
                    if (context == null) {
                        return;
                    }
                    String mime = context.getContentResolver().getType(uri);
                    String name = displayName(context, uri);
                    if (mime == null) {
                        mime = name != null && name.toLowerCase().endsWith(".png")
                            ? "image/png" : "image/jpeg";
                    }
                    if (!"image/jpeg".equals(mime) && !"image/png".equals(mime)) {
                        showInvalid();
                        return;
                    }
                    String ext = "image/png".equals(mime) ? ".png" : ".jpg";
                    String base = name == null ? "screenshot" : name.replaceAll("[^A-Za-z0-9._-]+", "_");
                    if (base.length() == 0) {
                        base = "screenshot";
                    }
                    if (base.toLowerCase().endsWith(".jpeg")) {
                        base = base.substring(0, base.length() - 5) + ".jpg";
                    }
                    if (!base.toLowerCase().endsWith(ext)) {
                        int dot = base.lastIndexOf('.');
                        base = (dot > 0 ? base.substring(0, dot) : base) + ext;
                    }
                    File dir = new File(context.getCacheDir(), "screenshots");
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    File file = new File(dir, base);
                    try (InputStream in = context.getContentResolver().openInputStream(uri);
                         OutputStream out = new FileOutputStream(file)) {
                        if (in == null) {
                            showInvalid();
                            return;
                        }
                        byte[] chunk = new byte[8192];
                        int read;
                        while ((read = in.read(chunk)) > 0) {
                            out.write(chunk, 0, read);
                        }
                    }
                    final String path = file.getAbsolutePath();
                    final Bitmap preview = previewBitmap(path);
                    if (preview == null) {
                        file.delete();
                        showInvalid();
                        return;
                    }
                    QuantaClient.post(() -> {
                        attachedPath = path;
                        if (previewView != null) {
                            previewView.setImageBitmap(preview);
                        }
                        if (attachRow != null) {
                            attachRow.setVisibility(View.GONE);
                        }
                        if (attachedRow != null) {
                            attachedRow.setVisibility(View.VISIBLE);
                        }
                        if (failView != null) {
                            failView.setVisibility(View.GONE);
                        }
                    });
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCrashReportSheet", "copyPickedImage: caught Throwable", t);
                    showInvalid();
                }
            });
            thread.setDaemon(true);
            thread.start();
        }

        private static Bitmap previewBitmap(String path) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, options);
            int sample = 1;
            int targetW = AndroidUtilities.displaySize.x;
            int targetH = AndroidUtilities.dp(360);
            while (options.outWidth / sample > targetW || options.outHeight / sample > targetH) {
                sample *= 2;
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, options);
        }

        private String displayName(Context context, Uri uri) {
            try (Cursor cursor = context.getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    return cursor.getString(0);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        private void showInvalid() {
            QuantaClient.post(() -> {
                if (failView != null) {
                    failView.setText(invalidLabel);
                    failView.setVisibility(View.VISIBLE);
                }
            });
        }

        private void clearAttachment() {
            deleteAttachmentFile();
            attachedPath = null;
            if (previewView != null) {
                previewView.setImageBitmap(null);
            }
            if (attachedRow != null) {
                attachedRow.setVisibility(View.GONE);
            }
            if (attachRow != null) {
                attachRow.setVisibility(View.VISIBLE);
            }
            if (failView != null) {
                failView.setVisibility(View.GONE);
            }
        }

        private void deleteAttachmentFile() {
            try {
                if (attachedPath != null) {
                    new File(attachedPath).delete();
                }
            } catch (Throwable ignored) {
            }
        }

        public static String uploadPhoto(String photoUrl, String path) throws Exception {
            File file = new File(path);
            String name = file.getName();
            boolean png = name.length() >= 4 && name.substring(name.length() - 4).equalsIgnoreCase(".png");
            String boundary = "----QuantaPhoto" + System.currentTimeMillis();
            HttpURLConnection connection = QuantaClient.open(photoUrl);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream();
                 InputStream in = new FileInputStream(file)) {
                out.write(("--" + boundary + "\r\n").getBytes("UTF-8"));
                out.write(("Content-Disposition: form-data; name=\"photo\"; filename=\"" + (png ? "screenshot.png" : "screenshot.jpg") + "\"\r\n").getBytes("UTF-8"));
                out.write(("Content-Type: " + (png ? "image/png" : "image/jpeg") + "\r\n\r\n").getBytes("UTF-8"));
                byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) > 0) {
                    out.write(chunk, 0, read);
                }
                out.write(("\r\n--" + boundary + "--\r\n").getBytes("UTF-8"));
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("HTTP " + status);
            }
            InputStream response = connection.getInputStream();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = response.read(chunk)) > 0) {
                buffer.write(chunk, 0, read);
            }
            response.close();
            return new String(buffer.toByteArray(), "UTF-8");
        }

        private String postReport(JSONObject body) throws Exception {
            HttpURLConnection connection = QuantaClient.open(endpoint);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            OutputStream out = connection.getOutputStream();
            out.write(body.toString().getBytes("UTF-8"));
            out.close();
            int status = connection.getResponseCode();
            if (status >= 200 && status < 300) {
                InputStream inputStream = connection.getInputStream();
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = inputStream.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                inputStream.close();
                JSONObject data = new JSONObject(new String(buffer.toByteArray(), "UTF-8"));
                if (!data.optBoolean("ok", false)) {
                    throw new IllegalStateException("server rejected report");
                }
                String bugId = String.valueOf(data.opt("bug_id"));
                String linkToken = data.optString("link_token", "");
                return ("null".equals(bugId) ? "" : bugId) + "\n" + linkToken
                    + "\n" + (data.optBoolean("duplicate", false) ? "1" : "0")
                    + "\n" + data.optLong("server_ms", -1);
            } else if (status == 429) {
                int retryAfter = 3600;
                try {
                    retryAfter = Integer.parseInt(connection.getHeaderField("Retry-After"));
                } catch (Throwable ignored) {
                }
                throw new IllegalStateException("rate_limited:" + (retryAfter >= 3600 ? rateLimitHour : rateLimitGap));
            } else {
                throw new IllegalStateException("HTTP " + status);
            }
        }

        public static void init(String json) {
            QuantaClient.init(json);
        }

        public static boolean showPayload(String token, String errorLine, String diagnostics,
                boolean manual, String fullLog, String addInfoCode,
                String addInfoStatus) {
            try {
                boolean showBotStart = false;
                try {
                    String doneKey = "bot_start_done";
                    if (!QuantaClient.truthy(QuantaClient.storeGet(doneKey))) {
                        showBotStart = !BotStart.hasBotDialog(UserConfig.selectedAccount);
                    }
                } catch (Throwable ignored) {
                    showBotStart = false;
                }
                JSONObject payload = new JSONObject();
                payload.put("token", token);
                payload.put("errorLine", errorLine == null ? "" : errorLine);
                payload.put("diagnostics", diagnostics == null ? "" : diagnostics);
                payload.put("endpoint", QuantaClient.bugEndpoint);
                payload.put("build", QuantaClient.build);
                payload.put("version", QuantaClient.version);
                boolean addInfo = addInfoCode != null
                    && addInfoCode.length() > 0;
                payload.put("addInfoCode", addInfo ? addInfoCode : "");
                payload.put("title", addInfo
                    ? QuantaClient.string("add_info_title",
                        "Add info to #{code}")
                        .replace("{code}", addInfoCode)
                    : QuantaClient.string(
                    manual ? "report_bug_title" : "crash_title",
                    manual ? "Report a bug" : "Quanta! hit a problem"));
                payload.put("subtitle", addInfo
                    ? QuantaClient.string("add_info_subtitle",
                        "This goes to the same report, not a new one. Status: {status}")
                        .replace("{status}", addInfoStatus == null
                            ? "" : addInfoStatus)
                    : QuantaClient.string(
                    manual ? "report_bug_subtitle" : "crash_subtitle",
                    manual ? "Found something wrong? Describe what happened, the last error from the logs is attached below."
                        : "Quanta! caught a crash or error in its own logs. Tell us what happened and it goes straight to the developer."));
                payload.put("errorLabel", addInfo
                    ? QuantaClient.string("add_info_report", "Your report")
                    : QuantaClient.string(
                    manual ? "report_bug_error_label" : "crash_error_label",
                    manual ? "Last error from logs" : "Error from logs"));
                payload.put("inputHint", addInfo
                    ? QuantaClient.string("add_info_hint",
                        "What else should the developer know?")
                    : QuantaClient.string(
                    manual ? "report_bug_input_hint" : "crash_input_hint",
                    manual ? "What went wrong?"
                        : "What were you doing when this happened? (optional)"));
                payload.put("manual", manual);
                payload.put("fullLog", fullLog == null ? "" : fullLog);
                payload.put("send", addInfo
                    ? QuantaClient.string("view_reports_add_info", "Add info")
                    : QuantaClient.string("crash_send", "Send bug report"));
                payload.put("sending", QuantaClient.string("crash_sending", "Sending..."));
                payload.put("close", QuantaClient.string("crash_close", "Close"));
                payload.put("rateLimitHour", QuantaClient.string("report_bug_rate_limit_hour",
                    "You already sent 5 reports in an hour. You can send again after 1 hour."));
                payload.put("rateLimitGap", QuantaClient.string("report_bug_rate_limit_gap",
                    "You just sent a report. Please wait a few minutes before sending another one."));
                payload.put("showBotStart", showBotStart && !addInfo);
                payload.put("botStartLabel", QuantaClient.string("bot_start_label",
                    "Let the bot message me back"));
                payload.put("botStartNote", QuantaClient.string("bot_start_note",
                    "* Sends /start to @QuantaHelperbot once and deletes it, so the bot can send updates about your report."));
                if (manual) {
                    payload.put("attachLabel", QuantaClient.string(
                        "report_bug_attach_screenshot", "Attach screenshot"));
                    payload.put("removeLabel", QuantaClient.string(
                        "report_bug_remove_screenshot", "Remove"));
                    payload.put("invalidLabel", QuantaClient.string(
                        "report_bug_screenshot_invalid",
                        "That file is not a JPG or PNG image"));
                }
                show(payload.toString());
                return true;
            } catch (Throwable t) {
                QuantaClient.e("[crashreport] sheet failed: " + t);
                return false;
            }
        }
    }

    public static class HighlightsSheet {
        private static final HashMap<String, BottomSheet> sheets = new HashMap<>();

        public static void clear() {
            java.util.List<BottomSheet> copy =
                new java.util.ArrayList<BottomSheet>(sheets.values());
            sheets.clear();
            for (BottomSheet sheet : copy) {
                try { sheet.dismiss(); } catch (Throwable ignored) {}
            }
            QuantaClient.i("[memory] highlights sheets cleared=" + copy.size());
        }

        public static void dismiss(String token) {
            BottomSheet sheet = sheets.remove(token);
            if (sheet != null) {
                try {
                    sheet.dismiss();
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaHighlightsSheet", "dismiss: caught Throwable", ignored);
                }
            }
        }

        public static BackupImageView show(String jsonText) {
            try {
                BaseFragment fragment = SheetUi.lastFragment();
                if (fragment == null) {
                    return null;
                }
                JSONObject json = new JSONObject(jsonText);
                String token = json.optString("token", "");
                Context context = fragment.getContext();
                BottomSheet bottomSheet = new BottomSheet(context, false, fragment.getResourceProvider());
                bottomSheet.setApplyBottomPadding(false);
                bottomSheet.setApplyTopPadding(false);
                bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray));
                boolean valueRows = json.optBoolean("valueRows", false);
                FrameLayout root = new FrameLayout(context);
                root.setBackground(SheetUi.sheetBackground(
                    Theme.getColor(Theme.key_windowBackgroundGray), valueRows ? 28 : 24));
                NestedScrollView scrollView = new NestedScrollView(context);
                root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0));
                LinearLayout contentLayout = new LinearLayout(context);
                contentLayout.setOrientation(LinearLayout.VERTICAL);
                scrollView.addView(contentLayout, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));
                if (valueRows) {
                    SheetUi.addHandle(context, contentLayout, 32, 12, 20);
                } else {
                    SheetUi.addHandle(context, contentLayout, 14);
                }
                BackupImageView iconView = new BackupImageView(context);
                String iconMode = json.optString("iconMode", "quanta");
                if (!"none".equals(iconMode)) {
                    if ("sticker".equals(iconMode)) {
                        String stickerPack = json.isNull("stickerPack")
                            ? null : json.optString("stickerPack", null);
                        if (stickerPack != null && stickerPack.length() > 0) {
                            SheetUi.loadStickerAvatar(iconView, stickerPack,
                                json.optInt("stickerIndex", 0), json.optInt("account", 0),
                                () -> iconView.setVisibility(android.view.View.GONE));
                        } else {
                            iconView.setVisibility(android.view.View.GONE);
                        }
                    } else {
                        iconView.setRoundRadius(AndroidUtilities.dp(36));
                        if (!json.optBoolean("customIcon", false)) {
                            SheetUi.loadQuantaIcon(iconView,
                                json.optString("svg", ""), json.optString("iconPack", ""));
                        }
                    }
                    contentLayout.addView(iconView, LayoutHelper.createLinear(72, 72,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));
                }
                TextView titleView = SheetUi.text(context, valueRows ? 24 : 20,
                    Theme.getColor(valueRows ? Theme.key_windowBackgroundWhiteBlackText
                        : Theme.key_dialogTextBlack), true, valueRows ? Gravity.START : Gravity.CENTER);
                titleView.setText(json.optString("title", ""));
                contentLayout.addView(titleView, LayoutHelper.createLinear(-1, -2,
                    Gravity.TOP, valueRows ? 12 : 16, valueRows ? 0 : 16, valueRows ? 12 : 16, 0));
                TextView subtitleView = SheetUi.text(context, valueRows ? 15 : 13,
                    Theme.getColor(valueRows ? Theme.key_windowBackgroundWhiteGrayText
                        : Theme.key_dialogTextGray3), false, valueRows ? Gravity.START : Gravity.CENTER);
                subtitleView.setText(json.optString("subtitle", ""));
                contentLayout.addView(subtitleView, LayoutHelper.createLinear(-1, -2,
                    Gravity.TOP, valueRows ? 12 : 16, 4, valueRows ? 12 : 16, valueRows ? 16 : 0));
                LinearLayout card = new LinearLayout(context);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(Theme.createRoundRectDrawable(
                    AndroidUtilities.dp(valueRows ? 20 : 14),
                    Theme.getColor(Theme.key_windowBackgroundWhite)));
                if (valueRows) {
                    card.setClipToOutline(true);
                }
                contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP,
                    valueRows ? 12 : 16, valueRows ? 0 : 16, valueRows ? 12 : 16, 0));
                JSONArray rows = json.optJSONArray("rows");
                boolean hasRowClicks = json.optBoolean("hasRowClicks", false);
                int checkedIndex = json.optInt("checkedIndex", -1);
                if (rows != null) {
                    for (int index = 0; index < rows.length(); index++) {
                        JSONArray rowData = rows.optJSONArray(index);
                        if (rowData == null) {
                            continue;
                        }
                        if (valueRows) {
                            TextCell cell = new TextCell(context, fragment.getResourceProvider());
                            cell.setTextAndValue(rowData.optString(0, ""), rowData.optString(1, ""),
                                index + 1 < rows.length());
                            if (rowData.length() > 2 && rowData.optBoolean(2, false)) {
                                cell.valueTextView.setTextColor(
                                    Theme.getColor(Theme.key_windowBackgroundWhiteValueText));
                                cell.valueTextView.setTypeface(AndroidUtilities.bold());
                            }
                            card.addView(cell, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0));
                            continue;
                        }
                        LinearLayout row = new LinearLayout(context);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                            AndroidUtilities.dp(14), AndroidUtilities.dp(12));
                        card.addView(row, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0));
                        FrameLayout iconBox = new FrameLayout(context);
                        GradientDrawable iconBoxBg = new GradientDrawable();
                        iconBoxBg.setCornerRadius(AndroidUtilities.dp(10));
                        iconBoxBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
                        iconBox.setBackground(iconBoxBg);
                        ImageView rowIcon = new ImageView(context);
                        int drawableId = SheetUi.drawableId(rowData.optString(0, ""));
                        if (drawableId != 0) {
                            rowIcon.setImageResource(drawableId);
                            rowIcon.setColorFilter(
                                Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon));
                        }
                        iconBox.addView(rowIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER, 0, 0, 0, 0));
                        row.addView(iconBox, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                        LinearLayout textBlock = new LinearLayout(context);
                        textBlock.setOrientation(LinearLayout.VERTICAL);
                        row.addView(textBlock, LayoutHelper.createLinear(0, -2, 1.0f,
                            Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
                        TextView rowTitle = SheetUi.text(context, 15,
                            Theme.getColor(Theme.key_dialogTextBlack), false, 0);
                        rowTitle.setText(rowData.optString(1, ""));
                        textBlock.addView(rowTitle, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 0, 0, 0));
                        String subText = rowData.optString(2, "");
                        if (subText.length() > 0) {
                            TextView rowSub = SheetUi.text(context, 13,
                                Theme.getColor(Theme.key_dialogTextGray3), false, 0);
                            rowSub.setText(subText);
                            textBlock.addView(rowSub, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 2, 0, 0));
                        }
                        if (hasRowClicks) {
                            try {
                                RadioButton radioView = new RadioButton(context);
                                radioView.setSize(AndroidUtilities.dp(20));
                                radioView.setColor(Theme.getColor(Theme.key_radioBackground),
                                    Theme.getColor(Theme.key_radioBackgroundChecked));
                                radioView.setChecked(index == checkedIndex, false);
                                row.addView(radioView, LayoutHelper.createLinear(20, 20,
                                    Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaHighlightsSheet", "show: caught Throwable", ignored);
                            }
                            JSONArray rowClickable = json.optJSONArray("rowClickable");
                            if (rowClickable != null && index < rowClickable.length()
                                    && rowClickable.optBoolean(index, false)) {
                                row.setClickable(true);
                                try {
                                    row.setForeground(Theme.getSelectorDrawable(false));
                                } catch (Throwable ignored) {
                                    com.quanta.core.QuantaLog.e("QuantaHighlightsSheet", "show: caught Throwable", ignored);
                                }
                                int rowIndex = index;
                                row.setOnClickListener(v ->
                                    SheetUi.pythonAction(token, "row", String.valueOf(rowIndex)));
                            }
                        }
                    }
                }
                String buttonText = json.isNull("buttonText") ? null : json.optString("buttonText", null);
                String button2Text = json.isNull("button2Text") ? null : json.optString("button2Text", null);
                if (buttonText == null) {
                    contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(28));
                } else {
                    int bottomPad = 90 + 12;
                    if (button2Text != null) {
                        bottomPad += valueRows ? 62 : 32;
                    }
                    contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(bottomPad));
                    LinearLayout footer = SheetUi.footer(context, LinearLayout.VERTICAL,
                        Theme.getColor(Theme.key_windowBackgroundGray));
                    if (valueRows) {
                        footer.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12),
                            AndroidUtilities.dp(20), AndroidUtilities.dp(24));
                    }
                    root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));
                    TextView exploreView = SheetUi.primaryButton(context, buttonText);
                    exploreView.setOnClickListener(v -> SheetUi.pythonAction(token, "button", ""));
                    footer.addView(exploreView, LayoutHelper.createLinear(-1, 50,
                        Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                    if (button2Text != null) {
                        TextView secondView = SheetUi.text(context, 15,
                            Theme.getColor(Theme.key_dialogTextGray3), false, Gravity.CENTER);
                        secondView.setText(button2Text);
                        secondView.setClickable(true);
                        secondView.setOnClickListener(v ->
                            SheetUi.pythonAction(token, "button2", ""));
                        if (valueRows) {
                            secondView.setGravity(Gravity.CENTER);
                            secondView.setBackground(Theme.createRoundRectDrawable(
                                AndroidUtilities.dp(25),
                                Theme.getColor(Theme.key_windowBackgroundWhite)));
                            footer.addView(secondView, LayoutHelper.createLinear(-1, 50,
                                Gravity.CENTER_VERTICAL, 0, 12, 0, 0));
                        } else {
                            footer.addView(secondView, LayoutHelper.createLinear(-1, -2,
                                Gravity.CENTER_HORIZONTAL, 0, 12, 0, 0));
                        }
                    }
                }
                bottomSheet.setOnDismissListener(dialog -> {
                    if (sheets.get(token) == bottomSheet) sheets.remove(token);
                    SheetUi.pythonAction(token, "dismiss", "");
                });
                BottomSheet previous = sheets.put(token, bottomSheet);
                if (previous != null && previous != bottomSheet) {
                    try { previous.dismiss(); } catch (Throwable ignored) {}
                }
                try {
                    bottomSheet.setCustomView(root);
                    bottomSheet.show();
                } catch (Throwable t) {
                    if (sheets.get(token) == bottomSheet) sheets.remove(token);
                    throw t;
                }
                return iconView;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaHighlightsSheet", "show: caught Throwable", t);
                SheetUi.log("ERROR", "highlights sheet failed: " + t);
                return null;
            }
        }

        public static void init(String json) {
            QuantaClient.init(json);
        }

        public static boolean showHighlights(final String jsonText) {
            if (Looper.myLooper() == null
                    || Looper.myLooper().getThread().getId()
                        != Looper.getMainLooper().getThread().getId()) {
                QuantaClient.i("[sheet] highlights queued to UI thread");
                QuantaClient.post(new Runnable() {
                    public void run() {
                        showHighlightsNow(jsonText);
                    }
                });
                return true;
            }
            return showHighlightsNow(jsonText);
        }

        private static boolean showHighlightsNow(String jsonText) {
            String token = "";
            try {
                JSONObject input = new JSONObject(jsonText);
                token = input.optString("token", "");
                JSONObject payload = new JSONObject();
                payload.put("token", token);
                payload.put("title", input.opt("title"));
                payload.put("subtitle", input.opt("subtitle"));
                payload.put("rows", input.optJSONArray("rows") == null
                    ? new JSONArray() : input.optJSONArray("rows"));
                payload.put("buttonText", input.opt("buttonText"));
                payload.put("button2Text", input.optBoolean("hasButton2", false)
                    ? input.opt("button2Text") : JSONObject.NULL);
                payload.put("hasRowClicks", input.optBoolean("hasRowClicks", false));
                payload.put("rowClickable", input.optJSONArray("rowClickable") == null
                    ? new JSONArray() : input.optJSONArray("rowClickable"));
                payload.put("checkedIndex", input.optInt("checkedIndex", -1));
                boolean customIcon = input.optBoolean("customIcon", false);
                payload.put("customIcon", customIcon);
                payload.put("iconMode", input.optString("iconMode", "quanta"));
                payload.put("stickerPack", input.opt("stickerPack"));
                payload.put("stickerIndex", input.optInt("stickerIndex", 0));
                payload.put("valueRows", input.optBoolean("valueRows", false));
                payload.put("account", UserConfig.selectedAccount);
                payload.put("svg", input.optString("svg", ""));
                payload.put("iconPack", input.optString("iconPack", ""));
                BackupImageView iconView = show(payload.toString());
                if (iconView == null) {
                    SheetUi.pythonAction(token, "dismiss", "");
                    return false;
                }
                if (customIcon) {
                    boolean loaded = false;
                    try {
                        String pack = input.isNull("pluginIconPack")
                            ? null : input.optString("pluginIconPack", null);
                        int index = input.optInt("pluginIconIndex", -1);
                        if (pack != null && index >= 0) {
                            loaded = SheetUi.loadPluginIcon(iconView, pack, index,
                                UserConfig.selectedAccount);
                        }
                    } catch (Throwable ignored) {
                        loaded = false;
                    }
                    if (!loaded) {
                        SheetUi.loadQuantaIcon(iconView,
                            input.optString("svg", ""), input.optString("iconPack", ""));
                    }
                }
                QuantaClient.i("[sheet] highlights shown");
                return true;
            } catch (Throwable t) {
                QuantaClient.e("highlights sheet failed: " + t);
                if (token.length() > 0) {
                    SheetUi.pythonAction(token, "dismiss", "");
                }
                return false;
            }
        }

    }

    public static class SheetUi {
        private static final HashMap<String, Integer> drawableCache = new HashMap<>();

        public static void log(String level, String msg) {
            com.quanta.core.QuantaLog.emitRaw(level, msg);
        }

        public static void pythonAction(String token, String action, String value) {
            Object handled = token != null && token.startsWith("backup-")
                ? QuantaDexLoader.extrasCall("com.quanta.others.QuantaBackup",
                "handleSheetAction", new Class<?>[]{String.class, String.class},
                token, action) : null;
            if (Boolean.TRUE.equals(handled)) {
                return;
            }
            try {
                Python.getInstance().getModule("ElyxPlugins.quanta.main")
                    .callAttr("nativeSheetAction", token, action, value);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaSheetUi", "pythonAction: caught Throwable", t);
                log("ERROR", "[sheets] action failed " + token + "/" + action + ": " + t);
            }
        }

        public static int drawableId(String name) {
            Integer id = drawableCache.get(name);
            if (id != null) {
                return id;
            }
            try {
                Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
                id = rDrawable.getField(name).getInt(null);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaSheetUi", "drawableId: caught Throwable", t);
                id = 0;
            }
            drawableCache.put(name, id);
            return id;
        }

        public static String jsonStr(JSONObject json, String key, String def) {
            String value = json.optString(key, def);
            return value == null || value.length() == 0 ? def : value;
        }

        public static int alpha(int color, int alpha) {
            return (color & 0xFFFFFF) | ((alpha & 0xFF) << 24);
        }

        public static GradientDrawable sheetBackground(int color) {
            return sheetBackground(color, 24);
        }

        public static GradientDrawable sheetBackground(int color, int radiusDp) {
            GradientDrawable bg = new GradientDrawable();
            float r = AndroidUtilities.dp(radiusDp);
            bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            bg.setColor(color);
            return bg;
        }

        public static GradientDrawable roundBackground(int radiusDp, int color) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(radiusDp));
            bg.setColor(color);
            return bg;
        }

        public static void addHandle(Context ctx, LinearLayout content, int bottomMargin) {
            addHandle(ctx, content, 36, 10, bottomMargin);
        }

        public static void addHandle(Context ctx, LinearLayout content, int width,
                                     int topMargin, int bottomMargin) {
            View handle = new View(ctx);
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setCornerRadius(AndroidUtilities.dp(2));
            handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3));
            handle.setBackground(handleBg);
            content.addView(handle, LayoutHelper.createLinear(width, 4,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, topMargin, 0, bottomMargin));
        }

        public static TextView text(Context ctx, int size, int color, boolean bold, int gravity) {
            TextView view = new TextView(ctx);
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
            view.setTextColor(color);
            if (bold) {
                view.setTypeface(AndroidUtilities.bold());
            }
            view.setGravity(gravity);
            return view;
        }

        public static TextView primaryButton(Context ctx, String label) {
            int blue = Theme.getColor(Theme.key_featuredStickers_addButton);
            TextView button = text(ctx, 16,
                Theme.getColor(Theme.key_featuredStickers_buttonText), true, Gravity.CENTER);
            button.setText(label);
            button.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), blue));
            try {
                button.setForeground(Theme.AdaptiveRipple.rect(blue, (float) AndroidUtilities.dp(25)));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaSheetUi", "primaryButton: caught Throwable", ignored);
            }
            button.setClickable(true);
            return button;
        }

        public static LinearLayout footer(Context ctx, int orientation, int bgColor) {
            LinearLayout footer = new LinearLayout(ctx);
            footer.setOrientation(orientation);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setBackgroundColor(bgColor);
            footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12),
                AndroidUtilities.dp(16), AndroidUtilities.dp(28));
            return footer;
        }

        public static BaseFragment lastFragment() {
            try {
                Class<?> launchActivityClass = Class.forName("org.telegram.ui.LaunchActivity");
                java.lang.reflect.Method getLastFragment = null;
                java.lang.reflect.Method fallback = null;
                for (java.lang.reflect.Method m : launchActivityClass.getDeclaredMethods()) {
                    if (m.getName().equals("getSafeLastFragment")) {
                        getLastFragment = m;
                        break;
                    }
                    if (m.getName().equals("getLastFragment")) {
                        fallback = m;
                    }
                }
                if (getLastFragment == null) {
                    getLastFragment = fallback;
                }
                if (getLastFragment == null) {
                    return null;
                }
                getLastFragment.setAccessible(true);
                Object fragment = getLastFragment.invoke(null);
                return fragment instanceof BaseFragment ? (BaseFragment) fragment : null;
            } catch (Throwable ignored) {
                return null;
            }
        }

        public static boolean hasFragment() {
            return lastFragment() != null;
        }

        public static String lastFragmentName() {
            BaseFragment fragment = lastFragment();
            return fragment == null ? "" : fragment.getClass().getName();
        }

        public static boolean loadPluginIcon(BackupImageView iconView, String pack, int index,
                                             int account) {
            try {
                BaseFragment fragment = lastFragment();
                if (fragment == null || pack == null || index < 0) {
                    return false;
                }
                MediaDataController.getInstance(account).setPlaceholderImageByIndex(
                    iconView, pack, index, "150_150", fragment.getResourceProvider());
                return true;
            } catch (Throwable t) {
                log("ERROR", "[sheets] plugin icon load failed: " + t);
                return false;
            }
        }

        public static TextView addFactRow(Context ctx, LinearLayout card, int blackText, int grayText,
                int dividerColor, boolean divider, String label, String value) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            card.addView(row, LayoutHelper.createLinear(-1, 44, 0, 0, 0, 0, 0));
            TextView labelView = text(ctx, 15, blackText, false, 0);
            labelView.setText(label);
            labelView.setSingleLine(true);
            row.addView(labelView, LayoutHelper.createLinear(0, -2, 1.0f, Gravity.CENTER_VERTICAL, 16, 0, 0, 0));
            TextView valueView = text(ctx, 15, grayText, false, Gravity.END);
            valueView.setText(value);
            valueView.setSingleLine(true);
            row.addView(valueView, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 0, 0, 16, 0));
            if (divider) {
                View div = new View(ctx);
                div.setBackgroundColor(dividerColor);
                card.addView(div, LayoutHelper.createLinear(-1, 1, 0, 16, 0, 0, 0));
            }
            return valueView;
        }

        public static void loadQuantaIcon(BackupImageView avatarView, String svgBase64, String iconPack) {
            try {
                if (Calendar.getInstance().get(Calendar.MONTH) == Calendar.DECEMBER
                        && loadDecemberSticker(avatarView, iconPack)) {
                    return;
                }
                if (svgBase64 == null || svgBase64.length() == 0) {
                    return;
                }
                byte[] raw = Base64.decode(svgBase64, Base64.DEFAULT);
                int size = AndroidUtilities.dp(216);
                SVG svg = SVG.getFromInputStream(new ByteArrayInputStream(raw));
                svg.setDocumentWidth(size);
                svg.setDocumentHeight(size);
                Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                svg.renderToCanvas(new Canvas(bitmap));
                avatarView.setImageBitmap(bitmap);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaSheetUi", "loadQuantaIcon: caught Throwable", t);
                log("DEBUG", "[dex_sheet] load quanta icon failed: " + t);
            }
        }

        private static boolean loadDecemberSticker(BackupImageView avatarView, String iconPack) {
            if (iconPack == null || iconPack.length() == 0) {
                return false;
            }
            return loadSticker(avatarView, iconPack, 1, UserConfig.selectedAccount, "216_216", null,
                "loadDecemberSticker", "[dex_sheet] december sticker response failed: ",
                "[dex_sheet] december sticker failed: ");
        }

        public static void loadStickerAvatar(BackupImageView avatarView, String packName,
                                             int index, int account) {
            loadStickerAvatar(avatarView, packName, index, account, null);
        }

        public static void loadStickerAvatar(BackupImageView avatarView, String packName,
                                             int index, int account, Runnable onFail) {
            loadSticker(avatarView, packName, index, account, "90_90", onFail,
                "loadStickerAvatar", "[bottom_sheet] sticker avatar response failed: ",
                "[bottom_sheet] load sticker avatar failed: ");
        }

        private static boolean loadSticker(BackupImageView avatarView, String packName, int index,
                int account, String size, Runnable onFail, String logName, String responseLog, String failLog) {
            try {
                MediaDataController media = MediaDataController.getInstance(account);
                if (media == null || index < 0 || packName == null
                        || packName.length() == 0) {
                    if (onFail != null) {
                        onFail.run();
                    }
                    return false;
                }
                // Same loading method exteraGram PluginCell uses for
                // plugin icon stickers.
                avatarView.getImageReceiver().setAutoRepeat(1);
                media.setPlaceholderImageByIndex(avatarView, packName, index,
                    size);
                log("DEBUG", "[sticker] load start pack=" + packName
                    + " index=" + index + " method=placeholder via="
                    + logName);
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaSheetUi", logName + ": caught Throwable", t);
                log("DEBUG", failLog + t);
                if (onFail != null) {
                    onFail.run();
                }
                return false;
            }
        }
    }

    public static class SheetCallbacks {
        private static final AtomicInteger tokenCounter = new AtomicInteger(0);
        private static final Map<String, Entry> callbacks =
            new ConcurrentHashMap<String, Entry>();

        private static class Entry {
            Runnable javaButton;
            Runnable javaButton2;
            Runnable javaDismiss;
        }

        public static String nextToken() {
            return "sheet" + tokenCounter.incrementAndGet();
        }

        public static void registerJava(String token, Runnable button,
                Runnable button2, Runnable dismiss) {
            Entry entry = new Entry();
            entry.javaButton = button;
            entry.javaButton2 = button2;
            entry.javaDismiss = dismiss;
            callbacks.put(token, entry);
        }

        public static void unregister(String token) {
            if (token != null) {
                callbacks.remove(token);
            }
        }

        public static void clear() {
            callbacks.clear();
        }

        public static boolean handle(String token, String action, String value) {
            try {
                Entry entry = callbacks.get(token);
                if (entry == null) {
                    return false;
                }
                if ("dismiss".equals(action)) {
                    callbacks.remove(token);
                    if (entry.javaDismiss != null) {
                        entry.javaDismiss.run();
                    }
                } else if ("button".equals(action) && entry.javaButton != null) {
                    callbacks.remove(token);
                    entry.javaButton.run();
                } else if ("button2".equals(action) && entry.javaButton2 != null) {
                    callbacks.remove(token);
                    entry.javaButton2.run();
                }
                return true;
            } catch (Throwable t) {
                QuantaClient.e("[sheets] action " + token + "/" + action + " failed: " + t);
                return true;
            }
        }
    }
}
