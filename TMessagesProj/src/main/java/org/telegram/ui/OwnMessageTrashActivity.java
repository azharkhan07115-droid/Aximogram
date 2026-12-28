package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.telegram.messenger.OwnMessageTrash;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;

import java.util.ArrayList;

public final class OwnMessageTrashActivity extends BaseFragment {
    private final ArrayList<OwnMessageTrash.Entry> entries = new ArrayList<>();
    private long ownerId;
    private final long dialogId;

    public OwnMessageTrashActivity() {
        this(0);
    }

    public OwnMessageTrashActivity(long dialogId) {
        this.dialogId = dialogId;
    }

    @Override
    public View createView(Context context) {
        ownerId = getUserConfig().getClientUserId();
        actionBar.setTitle(getString(dialogId == 0 ? R.string.AxiomGramOwnTrash : R.string.AxiomChatTrash));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.createMenu().addItem(1, R.drawable.msg_delete)
                .setContentDescription(getString(R.string.AxiomGramOwnTrashClear));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 1 && !entries.isEmpty()) {
                    showDialog(new AlertDialog.Builder(context, getResourceProvider())
                            .setTitle(getString(R.string.AxiomGramOwnTrashClear))
                            .setMessage(getString(dialogId == 0 ? R.string.AxiomGramOwnTrashClearConfirm : R.string.AxiomChatTrashClearConfirm))
                            .setPositiveButton(getString(R.string.Delete), (dialog, which) -> OwnMessageTrash.clear(ownerId, dialogId, OwnMessageTrashActivity.this::reload))
                            .setNegativeButton(getString(R.string.Cancel), null)
                            .create());
                }
            }
        });

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        fragmentView = layout;
        if (dialogId == 0) {
            TextCheckCell keep = new TextCheckCell(context, getResourceProvider());
            keep.setTextAndCheck(getString(R.string.AxiomGramKeepOwnText), OwnMessageTrash.isEnabled(ownerId), true);
            keep.setOnClickListener(view -> {
                boolean enabled = !OwnMessageTrash.isEnabled(ownerId);
                OwnMessageTrash.setEnabled(ownerId, enabled);
                keep.setChecked(enabled);
            });
            layout.addView(keep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        FrameLayout container = new FrameLayout(context);
        layout.addView(container, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        ListView list = new ListView(context);
        container.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView empty = new TextView(context);
        empty.setGravity(Gravity.CENTER);
        empty.setText(getString(R.string.AxiomGramOwnTrashEmpty));
        empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        container.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        list.setEmptyView(empty);
        adapter = new TrashAdapter();
        list.setAdapter(adapter);
        reload();
        return fragmentView;
    }

    private TrashAdapter adapter;

    private void reload() {
        OwnMessageTrash.read(ownerId, dialogId, loaded -> {
            entries.clear();
            entries.addAll(loaded);
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        });
    }

    private final class TrashAdapter extends BaseAdapter {
        @Override
        public int getCount() { return entries.size(); }

        @Override
        public OwnMessageTrash.Entry getItem(int position) { return entries.get(position); }

        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            TrashRow row = convertView instanceof TrashRow existing ? existing : new TrashRow(parent.getContext());
            row.message.setText(getItem(position).text());
            return row;
        }
    }

    private final class TrashRow extends LinearLayout {
        final TextView message;

        TrashRow(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(16), dp(12), dp(16), dp(12));

            message = new TextView(context);
            message.setTextSize(16);
            message.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            message.setAlpha(0.7f);
            message.setTextIsSelectable(true);
            addView(message);

            LinearLayout footer = new LinearLayout(context);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setPadding(0, dp(6), 0, 0);
            int red = getThemedColor(Theme.key_text_RedBold);
            ImageView icon = new ImageView(context);
            icon.setImageResource(R.drawable.msg_delete);
            icon.setColorFilter(red, PorterDuff.Mode.SRC_IN);
            footer.addView(icon, new LayoutParams(dp(16), dp(16)));
            TextView label = new TextView(context);
            label.setTextSize(13);
            label.setPadding(dp(6), 0, 0, 0);
            label.setTextColor(red);
            label.setText(getString(R.string.AxiomGramOwnTrashDeleted));
            footer.addView(label);
            addView(footer);
        }
    }
}
