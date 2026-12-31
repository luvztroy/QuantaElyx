package com.quanta.others.plugins;

import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaDataController;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CheckBox2;

public class QuantaCustomPill {
    private static String result = null;

    public static String pollResult() {
        String r = result;
        result = null;
        return r;
    }

    private static int dim(int v) {
        return v < 0 ? v : AndroidUtilities.dp(v);
    }

    static FrameLayout.LayoutParams frameLp(int w, int h, int gravity, int l, int t, int r, int b) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dim(w), dim(h), gravity);
        lp.setMargins(AndroidUtilities.dp(l), AndroidUtilities.dp(t), AndroidUtilities.dp(r), AndroidUtilities.dp(b));
        return lp;
    }

    static LinearLayout.LayoutParams linearLp(int w, int h, int gravity, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dim(w), dim(h));
        lp.gravity = gravity;
        lp.setMargins(AndroidUtilities.dp(l), AndroidUtilities.dp(t), AndroidUtilities.dp(r), AndroidUtilities.dp(b));
        return lp;
    }

    static LinearLayout.LayoutParams linearLpW(int w, int h, float weight, int gravity, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = linearLp(w, h, gravity, l, t, r, b);
        lp.weight = weight;
        return lp;
    }

    static View dragHandle(Context context) {
        View handle = new View(context);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(AndroidUtilities.dp(2));
        handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3));
        handle.setBackground(handleBg);
        return handle;
    }

    static TextView sheetTitle(Context context, String text) {
        TextView titleView = new TextView(context);
        titleView.setText(text);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        return titleView;
    }

    static TextView saveButton(Context context, String text) {
        TextView saveView = new TextView(context);
        saveView.setText(text);
        saveView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        saveView.setTypeface(AndroidUtilities.bold());
        saveView.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        saveView.setGravity(Gravity.CENTER);
        saveView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)));
        try {
            saveView.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), (float) AndroidUtilities.dp(25)));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCustomPill", "saveButton: caught Throwable", t);
        }
        saveView.setClickable(true);
        return saveView;
    }

    static LinearLayout pinnedFooter(Context context) {
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
        return footer;
    }

    static FrameLayout sheetRoot(Context context) {
        FrameLayout root = new FrameLayout(context);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setCornerRadii(new float[]{AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), 0, 0, 0, 0});
        sheetBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        root.setBackground(sheetBg);
        return root;
    }

    static LinearLayout whiteCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)));
        return card;
    }

    static class PluginInfo {
        String id;
        String name;
        String author;
        String pack;
        int index;
    }

    static List<PluginInfo> parsePlugins(String json) {
        List<PluginInfo> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONObject(json).getJSONArray("plugins");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                PluginInfo p = new PluginInfo();
                p.id = o.optString("id", "");
                p.name = o.optString("name", p.id);
                p.author = o.optString("author", "");
                p.pack = o.isNull("pack") ? null : o.optString("pack", null);
                p.index = o.optInt("index", -1);
                out.add(p);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCustomPill", "parsePlugins: caught Throwable", t);
        }
        return out;
    }

    static Set<String> parseCsv(String csv) {
        Set<String> out = new LinkedHashSet<>();
        if (csv != null && !csv.isEmpty()) {
            for (String s : csv.split(",")) {
                if (!s.isEmpty()) out.add(s);
            }
        }
        return out;
    }

    static String opt(JSONObject o, String key, String fallback) {
        try {
            String v = o.optString(key, fallback);
            return v == null || v.isEmpty() ? fallback : v;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCustomPill", "opt: caught Throwable", t);
            return fallback;
        }
    }

    public static class CreateSheet extends BottomSheet {
        private EditText nameField;
        private TextView doneButton;
        private final Set<String> selected;
        private final List<PluginInfo> plugins;
        private final Runnable onDone;
        private final String addPluginsText;
        private final String nameCannotBeEmpty;
        private final JSONObject strings;

        public CreateSheet(Context context, String json, Runnable onDone) {
            super(context, true);
            fixNavigationBar();
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            waitingKeyboard = true;
            smoothKeyboardAnimationEnabled = true;
            this.onDone = onDone;
            JSONObject root;
            try {
                root = new JSONObject(json);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCustomPill", "opt: caught Throwable", t);
                root = new JSONObject();
            }
            this.strings = root;
            this.plugins = parsePlugins(json);
            this.selected = parseCsv(root.optString("preselected", ""));
            this.addPluginsText = opt(root, "addPlugins", QuantaStrings.getString(QuantaStrings.ADD_PLUGINS, "Add plugins"));
            this.nameCannotBeEmpty = opt(root, "nameCannotBeEmpty", QuantaStrings.getString(QuantaStrings.NAME_CANNOT_BE_EMPTY, "Name cannot be empty."));
            setCustomView(createView(getContext()));
        }

        private View createView(Context context) {
            FrameLayout root = sheetRoot(context);

            NestedScrollView scrollView = new NestedScrollView(context);
            root.addView(scrollView, frameLp(-1, -1, Gravity.TOP, 0, 0, 0, 0));

            LinearLayout contentLayout = new LinearLayout(context);
            contentLayout.setOrientation(LinearLayout.VERTICAL);
            scrollView.addView(contentLayout, frameLp(-1, -2, Gravity.TOP, 0, 0, 0, 0));

            contentLayout.addView(dragHandle(context), linearLp(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14));
            contentLayout.addView(sheetTitle(context, opt(strings, "title", QuantaStrings.getString(QuantaStrings.NEW_PILL, "New pill"))), linearLp(-1, -2, Gravity.TOP, 16, 0, 16, 0));

            LinearLayout card = whiteCard(context);
            contentLayout.addView(card, linearLp(-1, -2, Gravity.TOP, 16, 16, 16, 0));

            nameField = new EditText(context);
            nameField.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
            nameField.setImeOptions(EditorInfo.IME_ACTION_DONE);
            nameField.setHint(opt(strings, "nameHint", QuantaStrings.getString(QuantaStrings.PILL_NAME, "Pill name")));
            nameField.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
            nameField.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            nameField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            nameField.setSingleLine(true);
            nameField.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
            nameField.setBackground(null);
            nameField.setText(strings.optString("initialName", ""));
            card.addView(nameField, linearLp(-1, 52, 0, 0, 0, 0, 0));
            nameField.setOnEditorActionListener((textView, i, keyEvent) -> {
                if (i == EditorInfo.IME_ACTION_DONE) {
                    doneButton.performClick();
                    return true;
                }
                return false;
            });

            LinearLayout addRow = new LinearLayout(context);
            addRow.setOrientation(LinearLayout.HORIZONTAL);
            addRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView addLabel = new TextView(context);
            addLabel.setText(addPluginsText);
            addLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            addLabel.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            addRow.addView(addLabel, linearLpW(0, -2, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            addRow.setOnClickListener(v -> {
                new PickerSheet(getContext(), plugins, selected,
                        addPluginsText, strings.optInt("account", 0), strings).show();
            });
            card.addView(addRow, linearLp(-1, 44, 0, 14, 0, 14, 0));

            contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100));

            LinearLayout footer = pinnedFooter(context);
            root.addView(footer, frameLp(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));

            doneButton = saveButton(context, opt(strings, "doneText", QuantaStrings.getString(QuantaStrings.CREATE_PILL, "Create")));
            doneButton.setOnClickListener(v -> doOnDone());
            footer.addView(doneButton, linearLp(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

            return root;
        }

        private void doOnDone() {
            if (nameField.length() == 0) {
                try {
                    AndroidUtilities.shakeView(nameField);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCustomPill", "doOnDone: caught Throwable", t);
                }
                return;
            }
            String name = nameField.getText().toString().trim();
            if (name.isEmpty()) {
                BulletinFactory.of(topBulletinContainer, resourcesProvider).createErrorBulletin(nameCannotBeEmpty).show();
                return;
            }
            StringBuilder sb = new StringBuilder(name);
            sb.append('\n');
            boolean first = true;
            for (String id : selected) {
                if (!first) sb.append(',');
                sb.append(id);
                first = false;
            }
            result = sb.toString();
            if (onDone != null) onDone.run();
            dismiss();
        }

        @Override
        public void onOpenAnimationEnd() {
            super.onOpenAnimationEnd();
            if (nameField != null) {
                nameField.requestFocus();
                try {
                    android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) nameField.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.showSoftInput(nameField, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCustomPill", "onOpenAnimationEnd: caught Throwable", t);
                }
            }
        }
    }

    public static class PickerSheet extends BottomSheet {
        private final List<PluginInfo> plugins;
        private final Set<String> selected;
        private final int account;
        private final JSONObject strings;
        private TextView subtitleView;
        private TextView selectAllPill;
        private final List<CheckBox2> checkboxes = new ArrayList<>();

        public PickerSheet(Context context, List<PluginInfo> plugins, Set<String> selected, String title, int account, JSONObject strings) {
            super(context, true);
            fixNavigationBar();
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            this.plugins = plugins;
            this.selected = selected;
            this.account = account;
            this.strings = strings != null ? strings : new JSONObject();
            setCustomView(createView(getContext(), title));
        }

        private void refreshHeader() {
            if (subtitleView != null) {
                subtitleView.setText(selected.size() + " / " + plugins.size());
            }
            if (selectAllPill != null) {
                boolean all = !plugins.isEmpty() && selected.size() == plugins.size();
                selectAllPill.setText(all ? opt(strings, "deselectAll", QuantaStrings.getString(QuantaStrings.DESELECT_ALL, "Deselect All")) : opt(strings, "selectAll", QuantaStrings.getString(QuantaStrings.SELECT_ALL, "Select all")));
            }
        }

        private View createView(Context context, String title) {
            FrameLayout root = sheetRoot(context);

            int screenDp = (int) (AndroidUtilities.displaySize.y
                / AndroidUtilities.density);
            int sheetDp = Math.min(192 + plugins.size() * 58,
                (int) (screenDp * 0.75f));
            com.quanta.core.QuantaLog.i("QuantaCustomPill",
                "[pill] picker sheet heightDp=" + sheetDp
                    + " screenDp=" + screenDp
                    + " plugins=" + plugins.size());
            NestedScrollView scrollView = new NestedScrollView(context);
            root.addView(scrollView, frameLp(-1, sheetDp, Gravity.TOP, 0, 0, 0, 0));

            LinearLayout contentLayout = new LinearLayout(context);
            contentLayout.setOrientation(LinearLayout.VERTICAL);
            scrollView.addView(contentLayout, frameLp(-1, -2, Gravity.TOP, 0, 0, 0, 0));

            contentLayout.addView(dragHandle(context), linearLp(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14));

            LinearLayout headerRow = new LinearLayout(context);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            contentLayout.addView(headerRow, linearLp(-1, -2, Gravity.TOP, 16, 0, 16, 0));

            LinearLayout titles = new LinearLayout(context);
            titles.setOrientation(LinearLayout.VERTICAL);
            headerRow.addView(titles, linearLpW(0, -2, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            titles.addView(sheetTitle(context, title), linearLp(-1, -2, 0, 0, 0, 0, 0));
            subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
            titles.addView(subtitleView, linearLp(-1, -2, 0, 0, 0, 0, 0));

            selectAllPill = new TextView(context);
            selectAllPill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            selectAllPill.setTypeface(AndroidUtilities.bold());
            selectAllPill.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            selectAllPill.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(18), Theme.getColor(Theme.key_windowBackgroundWhite)));
            selectAllPill.setGravity(Gravity.CENTER);
            selectAllPill.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
            selectAllPill.setOnClickListener(v -> {
                boolean all = !plugins.isEmpty() && selected.size() == plugins.size();
                if (all) {
                    selected.clear();
                } else {
                    for (PluginInfo p : plugins) selected.add(p.id);
                }
                for (int i = 0; i < checkboxes.size(); i++) {
                    checkboxes.get(i).setChecked(selected.contains(plugins.get(i).id), true);
                }
                refreshHeader();
            });
            headerRow.addView(selectAllPill, linearLp(-2, 36, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

            LinearLayout card = whiteCard(context);
            contentLayout.addView(card, linearLp(-1, -2, Gravity.TOP, 16, 16, 16, 0));

            for (PluginInfo p : plugins) {
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(Theme.getSelectorDrawable(false));
                row.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);

                BackupImageView imageView = new BackupImageView(context);
                imageView.setRoundRadius(AndroidUtilities.dp(10));
                if (p.pack != null && p.index >= 0) {
                    MediaDataController.getInstance(account).setPlaceholderImageByIndex(imageView, p.pack, p.index, "100_100");
                }
                row.addView(imageView, linearLp(42, 42, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setGravity(Gravity.CENTER_VERTICAL);
                TextView nameView = new TextView(context);
                nameView.setText(p.name);
                nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                nameView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                nameView.setSingleLine(true);
                nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                texts.addView(nameView, linearLp(-1, -2, 0, 0, 0, 0, 0));
                if (p.author != null && !p.author.isEmpty()) {
                    TextView authorView = new TextView(context);
                    authorView.setText(p.author);
                    authorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    authorView.setTextColor(Theme.getColor(Theme.key_dialogTextGray));
                    authorView.setSingleLine(true);
                    authorView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    texts.addView(authorView, linearLp(-1, -2, 0, 0, 0, 0, 0));
                }
                row.addView(texts, linearLpW(0, -2, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

                CheckBox2 checkbox = new CheckBox2(context, 21, resourcesProvider);
                checkbox.setColor(Theme.key_dialogRoundCheckBox, Theme.key_checkboxDisabled, Theme.key_dialogRoundCheckBoxCheck);
                checkbox.setDrawUnchecked(true);
                checkbox.setDrawBackgroundAsArc(10);
                checkbox.setChecked(selected.contains(p.id), false);
                checkboxes.add(checkbox);
                row.addView(checkbox, linearLp(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

                final PluginInfo fp = p;
                final CheckBox2 fcb = checkbox;
                row.setOnClickListener(v -> {
                    if (selected.contains(fp.id)) {
                        selected.remove(fp.id);
                        fcb.setChecked(false, true);
                    } else {
                        selected.add(fp.id);
                        fcb.setChecked(true, true);
                    }
                    refreshHeader();
                });

                card.addView(row, linearLp(-1, 58, 0, 0, 0, 0, 0));
            }

            contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100));
            refreshHeader();

            LinearLayout footer = pinnedFooter(context);
            root.addView(footer, frameLp(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));

            TextView doneView = saveButton(context, opt(strings, "pickerDone", QuantaStrings.getString(QuantaStrings.FILTER_DONE, "Done")));
            doneView.setOnClickListener(v -> dismiss());
            footer.addView(doneView, linearLp(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

            return root;
        }
    }

    public static void show(Context context, String json, Runnable onDone) {
        new CreateSheet(context, json, onDone).show();
    }
}
