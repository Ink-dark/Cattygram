/*
 * Cattygram — built-in public proxy settings (ported from qwq233/Nullgram).
 *
 * Copyright (C) 2019-2024 qwq233 <qwq233@qwq2333.top>
 * Portions (C) 2026 Cattygram contributors.
 * Licensed under GNU GPL v2 or later.
 *
 * Original: top.qwq2333.nullgram.activity.WsSettingsActivity
 *
 * Rewritten against stock Telegram's BaseFragment so it compiles on a clean
 * upstream tree with no Nullgram framework dependency.
 */
package org.cattygram.proxy;

import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import org.cattygram.proxy.WebSocketHelper.WsProvider;

public class WsSettingsActivity extends BaseFragment {

    private ListAdapter listAdapter;
    private RecyclerListView listView;

    private int settingsRow;
    private int providerRow;
    private int tlsRow;
    private int descriptionRow;
    private int rowCount;

    private final SharedConfig.ProxyInfo proxyInfo;

    public WsSettingsActivity(SharedConfig.ProxyInfo proxyInfo) {
        super();
        this.proxyInfo = proxyInfo;
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        updateRows();
        return true;
    }

    private void updateRows() {
        rowCount = 0;
        settingsRow = rowCount++;
        providerRow = rowCount++;
        tlsRow = rowCount++;
        descriptionRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonDrawable(new org.telegram.ui.ActionBar.BackDrawable(false));
        actionBar.setTitle(LocaleController.getString("PublicProxy", R.string.PublicProxy));
        actionBar.setAllowOverlayTitle(false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        listAdapter = new ListAdapter(context);

        org.telegram.ui.Components.FragmentRootLinearLayout root =
                new org.telegram.ui.Components.FragmentRootLinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        fragmentView = root;

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(listAdapter);
        listView.setVerticalScrollBarEnabled(false);
        root.addView(listView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        listView.setOnItemClickListener((view, position) -> {
            if (position == tlsRow) {
                WebSocketHelper.INSTANCE.toggleWsEnableTLS();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(WebSocketHelper.INSTANCE.getWsEnableTLS());
                }
                WebSocketHelper.INSTANCE.wsReloadConfig();
            } else if (position == providerRow) {
                showProviderDialog(context, view);
            }
        });

        return fragmentView;
    }

    private void showProviderDialog(Context context, View anchor) {
        var providers = WebSocketHelper.INSTANCE.getProviders();
        CharSequence[] names = providers.first.toArray(new CharSequence[0]);
        AlertDialog.Builder b = new AlertDialog.Builder(context);
        b.setTitle(LocaleController.getString("WsProvider", R.string.WsProvider));
        b.setItems(names, (dialog, which) -> {
            WsProvider p = providers.second.get(which);
            if (p == WsProvider.Custom) {
                showCustomHostDialog(context, p);
            } else {
                WebSocketHelper.INSTANCE.setCurrentProvider(p);
                WebSocketHelper.INSTANCE.wsReloadConfig();
                listAdapter.notifyItemChanged(providerRow);
                listAdapter.notifyItemChanged(descriptionRow);
            }
        });
        b.setNegativeButton(LocaleController.getString("Cancel", R.string.Cancel), null);
        showDialog(b.create());
    }

    private void showCustomHostDialog(Context context, WsProvider provider) {
        LinearLayout ll = new LinearLayout(context);
        ll.setOrientation(LinearLayout.VERTICAL);
        EditTextBoldCursor edit = new EditTextBoldCursor(context);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        edit.setText(WebSocketHelper.INSTANCE.getCurrentProvider().getHost());
        edit.setSingleLine(true);
        edit.setHintText(LocaleController.getString("WsProvider", R.string.WsProvider));
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        ll.addView(edit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 20, 6, 20, 6));
        AlertDialog.Builder b = new AlertDialog.Builder(context);
        b.setTitle(LocaleController.getString("WsCustomDescription", R.string.WsCustomDescription));
        b.setView(ll);
        b.setPositiveButton(LocaleController.getString("OK", R.string.OK), (d, w) -> {
            WebSocketHelper.INSTANCE.setCustomHost(edit.getText().toString());
            WebSocketHelper.INSTANCE.setCurrentProvider(provider);
            WebSocketHelper.INSTANCE.wsReloadConfig();
            listAdapter.notifyItemChanged(providerRow);
            listAdapter.notifyItemChanged(descriptionRow);
        });
        b.setNegativeButton(LocaleController.getString("Cancel", R.string.Cancel), null);
        showDialog(b.create());
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        ListAdapter(Context context) { this.mContext = context; }

        @Override
        public int getItemCount() { return rowCount; }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int p = holder.getAdapterPosition();
            return p == providerRow || p == tlsRow;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v;
            switch (viewType) {
                case 0: v = new ShadowSectionCell(mContext); break;
                case 1: v = new HeaderCell(mContext); break;
                case 2:
                    v = new TextCheckCell(mContext);
                    ThemeBind.backgroundColor(v, Theme.key_windowBackgroundWhite);
                    break;
                case 3:
                    v = new TextInfoPrivacyCell(mContext);
                    break;
                default:
                    v = new TextSettingsCell(mContext);
                    ThemeBind.backgroundColor(v, Theme.key_windowBackgroundWhite);
                    break;
            }
            v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(v);
        }

        @Override
        public int getItemViewType(int position) {
            if (position == descriptionRow) return 3;
            if (position == settingsRow) return 1;
            if (position == tlsRow) return 2;
            return 4;
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case 1:
                    ((HeaderCell) holder.itemView).setText(LocaleController.getString("Settings", R.string.Settings));
                    break;
                case 2:
                    ((TextCheckCell) holder.itemView).setTextAndCheck(
                            LocaleController.getString("WsEnableTls", R.string.WsEnableTls),
                            WebSocketHelper.INSTANCE.getWsEnableTLS(), true);
                    break;
                case 3: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(LocaleController.getString("NullgramWsDescription", R.string.NullgramWsDescription));
                    break;
                }
                case 4: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    WsProvider p = WebSocketHelper.INSTANCE.getCurrentProvider();
                    String value = (p == WsProvider.Custom) ? p.getHost() : p.name();
                    cell.setTextAndValue(LocaleController.getString("WsProvider", R.string.WsProvider), value, true);
                    break;
                }
            }
        }
    }
}
