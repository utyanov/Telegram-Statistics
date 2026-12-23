package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ProfileSearchCell;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CacheChart;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Premium.LimitReachedBottomSheet;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StickerEmptyView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.ViewPagerFixed;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;

public class StatisticsActivity extends BaseFragment {

    private static final int DAY = 0;
    private static final int WEEK = 1;
    private static final int MONTH = 2;
    private static final int YEAR = 3;
    private static final int ALL = 4;
    private static final int PAGE = 50;
    private static final int MAX_SELECTED = 10;
    private static final String PINNED_KEY = "statistics_pinned";

    private static final int[] PERIODS = {R.string.MessageStatsDay, R.string.MessageStatsWeek, R.string.MessageStatsMonth, R.string.MessageStatsYear, R.string.MessageStatsAllTime};
    private static final int[] FILTERS = {R.string.MessageStatsFilterAll, R.string.MessageStatsFilterPrivate, R.string.MessageStatsFilterGroups, R.string.MessageStatsFilterChannels, R.string.MessageStatsFilterBots};
    private static final int[] TYPES = {R.string.MessageStatsTypeText, R.string.MessageStatsTypePhoto, R.string.MessageStatsTypeVideo, R.string.MessageStatsTypeVoice, R.string.MessageStatsTypeRound, R.string.MessageStatsTypeSticker, R.string.MessageStatsTypeGif, R.string.MessageStatsTypeMusic, R.string.MessageStatsTypeFile};
    private static final int[] TYPE_ICONS = {R.drawable.filled_profile_edit_24, R.drawable.msg_photos, R.drawable.msg_video, R.drawable.msg_filled_data_voice, R.drawable.input_video, R.drawable.msg_sticker, R.drawable.msg_gif, R.drawable.msg_filled_data_music, R.drawable.msg_filled_data_files};
    private static final int[] TYPE_COLORS = {
        Theme.key_statisticChartLine_blue,
        Theme.key_statisticChartLine_green,
        Theme.key_statisticChartLine_purple,
        Theme.key_statisticChartLine_orange,
        Theme.key_statisticChartLine_red,
        Theme.key_statisticChartLine_golden,
        Theme.key_statisticChartLine_cyan,
        Theme.key_statisticChartLine_indigo,
        Theme.key_statisticChartLine_lightblue
    };
    private static final int[] PARTICLES = {R.raw.cache_other, R.raw.cache_photos, R.raw.cache_videos, R.raw.cache_music, R.raw.cache_videos, R.raw.cache_stickers, R.raw.cache_videos, R.raw.cache_music, R.raw.cache_documents};

    private static class Entry {
        long dialogId;
        long date;
        int type;
    }

    private static class ChatCell extends ProfileSearchCell {
        boolean pinned;
        private final Drawable pin;

        ChatCell(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, resourcesProvider);
            pin = context.getResources().getDrawable(R.drawable.list_pin).mutate();
            pin.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_chats_pinnedIcon), PorterDuff.Mode.SRC_IN));
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            return false;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (pinned) {
                int right = getWidth() - dp(14);
                int top = (getHeight() - pin.getIntrinsicHeight()) / 2;
                pin.setBounds(right - pin.getIntrinsicWidth(), top, right, top + pin.getIntrinsicHeight());
                pin.draw(canvas);
            }
        }
    }

    private static class TypeRow extends FrameLayout {
        private final SettingsActivity.SettingCell.Background icon = new SettingsActivity.SettingCell.Background();
        private final ImageView iconView;
        private final AnimatedTextView percentView;
        private final AnimatedTextView valueView;

        TypeRow(Context context, String title, int iconId) {
            super(context);
            iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconView.setImageResource(iconId);
            iconView.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            iconView.setPadding(dp(2), dp(2), dp(2), dp(2));
            iconView.setBackground(icon);
            addView(iconView, LayoutHelper.createFrame(28, 28, Gravity.LEFT | Gravity.CENTER_VERTICAL, 18, 0, 0, 0));

            LinearLayout texts = new LinearLayout(context);
            texts.setGravity(Gravity.CENTER_VERTICAL);
            TextView titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            titleView.setSingleLine(true);
            titleView.setText(title);
            texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            percentView = createNumber(context, 13, Theme.key_windowBackgroundWhiteBlackText, Gravity.LEFT);
            percentView.setTypeface(AndroidUtilities.bold());
            texts.addView(percentView, LayoutHelper.createLinear(64, 20, Gravity.CENTER_VERTICAL, 6, 1, 0, 0));
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT, 64, 0, 116, 0));

            valueView = createNumber(context, 16, Theme.key_windowBackgroundWhiteBlueText, Gravity.RIGHT);
            addView(valueView, LayoutHelper.createFrame(90, 24, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 20, 0));
        }

        private static AnimatedTextView createNumber(Context context, int size, int colorKey, int gravity) {
            AnimatedTextView view = new AnimatedTextView(context, false, true, true);
            view.setTextSize(dp(size));
            view.setTextColor(Theme.getColor(colorKey));
            view.setGravity(gravity);
            view.setAnimationProperties(0.6f, 0, 350, CubicBezierInterpolator.EASE_OUT_QUINT);
            return view;
        }

        void set(int color, String percent, String value, boolean animated) {
            icon.setColor(color, ColorUtils.blendARGB(color, 0xFF000000, 0.12f));
            icon.setDrawBorder(Theme.isCurrentThemeDark());
            percentView.setText(percent, animated, true);
            valueView.setText(value, animated, true);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(50), MeasureSpec.EXACTLY));
        }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();
    private final HashMap<Long, TLObject> peers = new HashMap<>();
    private final HashMap<Long, Integer> byChat = new HashMap<>();
    private final HashMap<Long, ChatCell> topCells = new HashMap<>();
    private final HashMap<Long, ChatCell> searchCells = new HashMap<>();
    private final HashSet<Long> pinned = new HashSet<>();
    private final HashSet<Long> selected = new HashSet<>();
    private final boolean[] hidden = new boolean[TYPES.length];
    private final int[] counts = new int[TYPES.length];

    private boolean loading = true;
    private boolean searching;
    private String query = "";
    private int period = ALL;
    private int offset;
    private int filter;
    private int limit = PAGE;

    private UniversalRecyclerView list;
    private UniversalRecyclerView searchList;
    private StickerEmptyView searchEmpty;
    private StickerEmptyView chartEmpty;
    private View topOverlay;
    private LinearLayout header;
    private CacheChart chart;
    private TextView periodView;
    private ImageView previousView;
    private ImageView nextView;
    private ActionBarMenuItem searchItem;
    private ActionBarMenuItem pinItem;
    private Drawable pinBackground;
    private FrameLayout filtersView;
    private FrameLayout searchFiltersView;
    private int searchFilter;
    private FrameLayout moreView;
    private final TypeRow[] cells = new TypeRow[TYPES.length];
    private int insetTop;
    private int insetBottom;

    @Override
    public boolean onFragmentCreate() {
        load();
        return super.onFragmentCreate();
    }

    private void load() {
        final long selfId = getUserConfig().getClientUserId();
        getMessagesStorage().getStorageQueue().postRunnable(() -> {
            final ArrayList<Entry> result = new ArrayList<>();
            final ArrayList<TLRPC.User> users = new ArrayList<>();
            final ArrayList<TLRPC.Chat> chats = new ArrayList<>();
            SQLiteCursor cursor = null;
            try {
                cursor = getMessagesStorage().getDatabase().queryFinalized("SELECT uid, date, data FROM messages_v2 WHERE (out = 1 OR uid = " + selfId + ") AND mid > 0");
                final LinkedHashSet<Long> userIds = new LinkedHashSet<>();
                final LinkedHashSet<Long> groupIds = new LinkedHashSet<>();
                while (cursor.next()) {
                    NativeByteBuffer data = cursor.byteBufferValue(2);
                    if (data == null) {
                        continue;
                    }
                    TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    data.reuse();
                    if (message == null || message.action != null && !(message.action instanceof TLRPC.TL_messageActionEmpty)) {
                        continue;
                    }
                    int type = getType(message);
                    if (type < 0) {
                        continue;
                    }
                    Entry entry = new Entry();
                    entry.dialogId = cursor.longValue(0);
                    entry.date = cursor.intValue(1) * 1000L;
                    entry.type = type;
                    result.add(entry);
                    if (!DialogObject.isEncryptedDialog(entry.dialogId)) {
                        if (entry.dialogId > 0) {
                            userIds.add(entry.dialogId);
                        } else {
                            groupIds.add(-entry.dialogId);
                        }
                    }
                }
                if (!userIds.isEmpty()) {
                    getMessagesStorage().getUsersInternal(new ArrayList<>(userIds), users);
                }
                if (!groupIds.isEmpty()) {
                    getMessagesStorage().getChatsInternal(TextUtils.join(",", groupIds), chats);
                }
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                getMessagesController().putUsers(users, true);
                getMessagesController().putChats(chats, true);
                for (TLRPC.User user : users) {
                    peers.put(user.id, user);
                }
                for (TLRPC.Chat chat : chats) {
                    peers.put(-chat.id, chat);
                }
                TLRPC.User self = getUserConfig().getCurrentUser();
                if (self != null) {
                    peers.put(self.id, self);
                }
                entries.clear();
                entries.addAll(result);
                loading = false;
                refresh();
            });
        });
    }

    private int getType(TLRPC.Message message) {
        TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media == null || media instanceof TLRPC.TL_messageMediaEmpty || media instanceof TLRPC.TL_messageMediaWebPage) {
            return 0;
        }
        if (MessageObject.isVoiceMessage(message)) {
            return 3;
        }
        if (MessageObject.isRoundVideoMessage(message)) {
            return 4;
        }
        if (MessageObject.isStickerMessage(message) || MessageObject.isAnimatedStickerMessage(message)) {
            return 5;
        }
        if (MessageObject.isGifMessage(message)) {
            return 6;
        }
        if (MessageObject.isVideoMessage(message)) {
            return 2;
        }
        if (MessageObject.isMusicMessage(message)) {
            return 7;
        }
        if (media instanceof TLRPC.TL_messageMediaPhoto) {
            return 1;
        }
        if (media instanceof TLRPC.TL_messageMediaDocument) {
            return 8;
        }
        return -1;
    }

    private Calendar getStart(int kind, int shift) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        if (kind == DAY) {
            calendar.add(Calendar.DAY_OF_MONTH, shift);
        } else if (kind == WEEK) {
            calendar.add(Calendar.DAY_OF_MONTH, -((calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7) + shift * 7);
        } else if (kind == MONTH) {
            calendar.set(Calendar.DAY_OF_MONTH, 1);
            calendar.add(Calendar.MONTH, shift);
        } else if (kind == YEAR) {
            calendar.set(Calendar.DAY_OF_YEAR, 1);
            calendar.add(Calendar.YEAR, shift);
        } else {
            calendar.setTimeInMillis(0);
        }
        return calendar;
    }

    private long getEnd() {
        return period == ALL ? Long.MAX_VALUE : getStart(period, offset + 1).getTimeInMillis();
    }

    private String format(String pattern, long date) {
        return new SimpleDateFormat(pattern, LocaleController.getInstance().getCurrentLocale()).format(date);
    }

    private String getPeriodTitle() {
        long from = getStart(period, offset).getTimeInMillis();
        if (period == DAY) {
            return offset == 0 ? getString(R.string.MessageStatsToday) : offset == -1 ? getString(R.string.MessageStatsYesterday) : format("d MMMM yyyy", from);
        }
        if (period == WEEK) {
            return getRange(from, getEnd() - 1);
        }
        if (period == MONTH) {
            return getRange(from, getEnd() - 1);
        }
        return period == YEAR ? format("yyyy", from) : getString(R.string.MessageStatsForAllTime);
    }

    private String getRange(long from, long to) {
        String start = "d";
        if (!format("yyyy", from).equals(format("yyyy", to))) {
            start = "d MMMM yyyy";
        } else if (!format("M", from).equals(format("M", to))) {
            start = "d MMMM";
        }
        return formatString(R.string.MessageStatsRange, format(start, from), format("d MMMM yyyy", to));
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyInsets();
    }

    private void applyInsets() {
        if (list == null) {
            return;
        }
        int bar = ActionBar.getCurrentActionBarHeight();
        int tabs = searching ? dp(52) : 0;
        ViewGroup.LayoutParams params = topOverlay.getLayoutParams();
        params.height = insetTop + bar + tabs;
        topOverlay.setLayoutParams(params);
        searchFiltersView.setTranslationY(insetTop + bar);
        BaseFragmentSimpleGlass.setListViewParams(list, insetTop, insetBottom, bar, 0);
        BaseFragmentSimpleGlass.setListViewParams(searchList, insetTop, insetBottom, bar + dp(52), 0);
        searchEmpty.setPadding(0, insetTop + bar + dp(52), 0, insetBottom);
    }

    @Override
    public View createView(Context context) {
        searching = false;
        query = "";
        topCells.clear();
        searchCells.clear();
        selected.clear();
        pinned.clear();
        for (String value : MessagesController.getMainSettings(currentAccount).getStringSet(PINNED_KEY, new HashSet<>())) {
            pinned.add(Long.parseLong(value));
        }

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(getString(R.string.MessageStatsTitle));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    if (selected.isEmpty()) {
                        finishFragment();
                    } else {
                        clearSelection();
                    }
                } else if (id == 2) {
                    togglePinned();
                }
            }
        });
        searchItem = simpleActionBar.createMenu().addItem(1, R.drawable.outline_header_search, getResourceProvider()).setIsSearchField(true);
        searchItem.setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
            @Override
            public void onSearchExpand() {
                setSearching(true);
            }

            @Override
            public void onSearchCollapse() {
                setSearching(false);
            }

            @Override
            public void onTextChanged(EditText editText) {
                query = editText.getText().toString().trim().toLowerCase();
                refreshSearch();
            }
        });
        searchItem.setSearchFieldHint(getString(R.string.MessageStatsSearchHint));
        pinItem = simpleActionBar.createMenu().addItem(2, R.drawable.msg_pin, getResourceProvider());
        pinItem.setVisibility(View.GONE);
        pinBackground = pinItem.getBackground();

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        createHeader(context);

        list = new UniversalRecyclerView(this, this::fillItems, (item, view, position, x, y) -> {}, (item, view, position, x, y) -> false);
        list.adapter.setApplyBackground(false);
        list.setSections();
        list.setSectionsDrawBackground(true);
        list.setCaptureSectionsDecoratorAllowed(true);
        list.setClipToPadding(false);
        glassEngine.addScrolledView(list);
        frameLayout.addView(list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        searchList = new UniversalRecyclerView(this, this::fillSearchItems, (item, view, position, x, y) -> {}, (item, view, position, x, y) -> false);
        searchList.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        searchList.setClipToPadding(false);
        searchList.setVisibility(View.GONE);
        glassEngine.addScrolledView(searchList);
        frameLayout.addView(searchList, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        searchFilter = 0;
        searchFiltersView = createFilters(context, index -> {
            searchFilter = index;
            refreshSearch();
        });
        searchFiltersView.setVisibility(View.GONE);

        searchEmpty = createEmpty(context, getString(R.string.MessageStatsNotFound), getString(R.string.MessageStatsChangeQuery));
        searchEmpty.setVisibility(View.GONE);
        frameLayout.addView(searchEmpty, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        topOverlay = new View(context);
        frameLayout.addView(topOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, Gravity.TOP));

        frameLayout.addView(searchFiltersView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 52, Gravity.TOP));

        getBaseSimpleGlass().setViews(frameLayout, list, simpleActionBar, getResourceProvider());
        getBaseSimpleGlass().setCapture((canvas, position) -> {
            RecyclerListView current = searching ? searchList : list;
            Blur3Utils.captureRelativeParent(current, canvas, position, current, frameLayout);
        });
        getBaseSimpleGlass().setClipView(null);
        topOverlay.setBackground(getBaseSimpleGlass().createActionBarFadeDrawable(topOverlay));
        simpleActionBar.setBackground(null);

        fragmentView = frameLayout;
        applyInsets();
        refresh();
        return fragmentView;
    }

    private void createHeader(Context context) {
        header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        chart = new CacheChart(context, TYPES.length, TYPE_COLORS, CacheChart.TYPE_CACHE, PARTICLES) {
            @Override
            protected String[] formatTotal(long sum) {
                return new String[] {String.valueOf(sum), ""};
            }

            @Override
            protected String emptyUnit() {
                return "";
            }

            @Override
            protected float topTextOffset() {
                return 0;
            }
        };
        header.addView(chart, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 200));

        chartEmpty = createEmpty(context, getString(R.string.MessageStatsNoMessages), "");
        chartEmpty.setVisibility(View.GONE);
        View emptyContent = (View) chartEmpty.stickerView.getParent();
        ((FrameLayout.LayoutParams) emptyContent.getLayoutParams()).setMargins(dp(16), 0, dp(16), 0);
        chartEmpty.stickerView.getLayoutParams().width = dp(140);
        chartEmpty.stickerView.getLayoutParams().height = dp(140);
        ((LinearLayout.LayoutParams) chartEmpty.title.getLayoutParams()).topMargin = dp(6);
        ((LinearLayout.LayoutParams) chartEmpty.subtitle.getLayoutParams()).topMargin = dp(4);
        header.addView(chartEmpty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 200));

        TextView title = createText(context, 20, Theme.key_windowBackgroundWhiteBlackText, true);
        title.setText(getString(R.string.MessageStatsYourMessages));
        header.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        FrameLayout navigation = new FrameLayout(context);
        previousView = createArrow(context, R.drawable.attach_arrow_left);
        previousView.setOnClickListener(v -> {
            offset--;
            refresh();
        });
        periodView = createText(context, 14, Theme.key_windowBackgroundWhiteGrayText, false);
        periodView.setPadding(dp(8), 0, dp(8), 0);
        periodView.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 2));
        Drawable select = context.getResources().getDrawable(R.drawable.arrows_select).mutate();
        select.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN));
        select.setBounds(0, 0, dp(16), dp(16));
        periodView.setCompoundDrawables(null, null, select, null);
        periodView.setCompoundDrawablePadding(dp(4));
        periodView.setOnClickListener(v -> showPeriods());
        nextView = createArrow(context, R.drawable.attach_arrow_right);
        nextView.setOnClickListener(v -> {
            offset++;
            refresh();
        });
        navigation.addView(previousView, LayoutHelper.createFrame(48, 36, Gravity.LEFT | Gravity.CENTER_VERTICAL, 4, 0, 0, 0));
        navigation.addView(periodView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 28, Gravity.CENTER));
        navigation.addView(nextView, LayoutHelper.createFrame(48, 36, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 4, 0));
        header.addView(navigation, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP, 0, 0, 0, 4));

        for (int i = 0; i < TYPES.length; i++) {
            final int index = i;
            cells[i] = new TypeRow(context, getString(TYPES[i]), TYPE_ICONS[i]);
            cells[i].setForeground(Theme.getSelectorDrawable(false));
            cells[i].setOnClickListener(v -> toggle(index));
        }

        filtersView = createFilters(context, index -> {
            filter = index;
            limit = PAGE;
            clearSelection();
        });

        moreView = new FrameLayout(context);
        ButtonWithCounterView more = new ButtonWithCounterView(context, getResourceProvider()).setRound();
        more.setText(getString(R.string.MessageStatsShowMore), false);
        more.setOnClickListener(v -> {
            limit += PAGE;
            list.adapter.update(true);
        });
        moreView.addView(more, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.CENTER, 16, 0, 16, 0));
    }

    private FrameLayout createFilters(Context context, Utilities.Callback<Integer> onSelect) {
        FrameLayout layout = new FrameLayout(context);
        View background = new View(context);
        background.setBackground(Theme.createRoundRectDrawable(dp(18), Theme.getColor(Theme.key_windowBackgroundWhite)));
        layout.addView(background, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.CENTER_VERTICAL, 12, 0, 12, 0));

        ViewPagerFixed.TabsView tabs = new ViewPagerFixed.TabsView(context, true, ViewPagerFixed.SELECTOR_TYPE_BUBBLE_STYLE, getResourceProvider());
        tabs.tabMarginDp = 10;
        for (int i = 0; i < FILTERS.length; i++) {
            tabs.addTab(i, getString(FILTERS[i]));
        }
        tabs.setDelegate(new ViewPagerFixed.TabsView.TabsViewDelegate() {
            @Override
            public void onPageSelected(int page, boolean forward) {
                onSelect.run(page);
            }
        });
        tabs.finishAddingTabs();
        layout.addView(tabs, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.CENTER_VERTICAL, 12, 0, 12, 0));
        return layout;
    }

    private ImageView createArrow(Context context, int resId) {
        ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER);
        image.setImageResource(resId);
        image.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteValueText), PorterDuff.Mode.SRC_IN));
        image.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 1));
        return image;
    }

    private void setArrowEnabled(ImageView arrow, boolean enabled) {
        arrow.setEnabled(enabled);
        arrow.setAlpha(enabled ? 1f : 0.35f);
    }

    private StickerEmptyView createEmpty(Context context, String title, String subtitle) {
        StickerEmptyView view = new StickerEmptyView(context, null, StickerEmptyView.STICKER_TYPE_SEARCH, getResourceProvider());
        view.title.setText(title);
        view.subtitle.setText(subtitle);
        return view;
    }

    private TextView createText(Context context, int size, int colorKey, boolean bold) {
        TextView textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        textView.setTextColor(Theme.getColor(colorKey));
        textView.setGravity(Gravity.CENTER);
        textView.setSingleLine(true);
        textView.setIncludeFontPadding(false);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) {
            textView.setTypeface(AndroidUtilities.bold());
        }
        return textView;
    }

    private void showPeriods() {
        ItemOptions options = ItemOptions.makeOptions(this, periodView);
        for (int i = 0; i < PERIODS.length; i++) {
            final int index = i;
            options.addChecked(period == i, getString(PERIODS[i]), () -> {
                period = index;
                offset = 0;
                limit = PAGE;
                refresh();
            });
        }
        options.addGap();
        options.add(R.drawable.msg_calendar2, getString(R.string.MessageStatsPickDay), this::pickDate);
        options.show();
    }

    private void pickDate() {
        if (getParentActivity() == null) {
            return;
        }
        Calendar current = getStart(DAY, period == DAY ? offset : 0);
        DatePickerDialog dialog = new DatePickerDialog(getParentActivity(), (picker, year, month, day) -> {
            Calendar date = getStart(DAY, 0);
            long today = date.getTimeInMillis();
            date.set(year, month, day);
            period = DAY;
            offset = (int) Math.min(0, Math.round((date.getTimeInMillis() - today) / 86400000.0));
            refresh();
        }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        showDialog(dialog);
    }

    private void toggle(int index) {
        int visible = 0;
        for (int i = 0; i < TYPES.length; i++) {
            if (counts[i] > 0 && !hidden[i]) {
                visible++;
            }
        }
        if (!hidden[index] && counts[index] > 0 && visible <= 1) {
            return;
        }
        hidden[index] = !hidden[index];
        refresh();
    }

    private void toggleSelected(long dialogId) {
        if (dialogId == getUserConfig().getClientUserId()) {
            return;
        }
        if (!selected.remove(dialogId)) {
            if (selected.size() >= MAX_SELECTED) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, formatString(R.string.MessageStatsSelectLimit, MAX_SELECTED)).show();
                return;
            }
            selected.add(dialogId);
        }
        updateSelection();
        list.adapter.update(true);
    }

    private void clearSelection() {
        selected.clear();
        updateSelection();
        list.adapter.update(true);
    }

    private void updateSelection() {
        boolean active = !selected.isEmpty();
        searchItem.setVisibility(active ? View.GONE : View.VISIBLE);
        pinItem.setVisibility(active ? View.VISIBLE : View.GONE);
        simpleActionBar.setTitle(active ? String.valueOf(selected.size()) : getString(R.string.MessageStatsTitle));
        if (!active) {
            return;
        }
        int count = 0;
        for (Long dialogId : selected) {
            if (pinned.contains(dialogId)) {
                count++;
            }
        }
        boolean unpin = count == selected.size();
        boolean disabled = !unpin && (count > 0 || !getUserConfig().isPremium() && selected.size() > getPinLimit());
        pinItem.setIcon(unpin ? R.drawable.msg_unpin : R.drawable.msg_pin);
        pinItem.setEnabled(!disabled);
        pinItem.setAlpha(disabled ? 0.45f : 1f);
        pinItem.setBackground(disabled ? null : pinBackground);
    }

    private int getPinLimit() {
        return getUserConfig().isPremium()
            ? getMessagesController().config.dialogFiltersPinnedLimitPremium.get()
            : getMessagesController().config.dialogFiltersPinnedLimitDefault.get();
    }

    private void showPinLimit() {
        LimitReachedBottomSheet sheet = new LimitReachedBottomSheet(this, getContext(), LimitReachedBottomSheet.TYPE_PIN_DIALOGS, currentAccount, getResourceProvider());
        sheet.setCurrentValue(getPinLimit());
        showDialog(sheet);
    }

    private void togglePinned() {
        if (pinned.containsAll(selected)) {
            pinned.removeAll(selected);
        } else {
            HashSet<Long> result = new HashSet<>(pinned);
            result.addAll(selected);
            if (result.size() > getPinLimit()) {
                showPinLimit();
                return;
            }
            pinned.addAll(selected);
        }
        HashSet<String> values = new HashSet<>();
        for (Long dialogId : pinned) {
            values.add(String.valueOf(dialogId));
        }
        MessagesController.getMainSettings(currentAccount).edit().putStringSet(PINNED_KEY, values).apply();
        clearSelection();
    }

    private void setSearching(boolean value) {
        searching = value;
        query = "";
        list.setVisibility(value ? View.GONE : View.VISIBLE);
        searchList.setVisibility(value ? View.VISIBLE : View.GONE);
        searchList.setAlpha(0f);
        searchList.animate().alpha(1f).setDuration(150).start();
        searchFiltersView.setVisibility(value ? View.VISIBLE : View.GONE);
        applyInsets();
        fragmentView.setBackgroundColor(Theme.getColor(value ? Theme.key_windowBackgroundWhite : Theme.key_windowBackgroundGray));
        if (value) {
            refreshSearch();
        } else {
            searchEmpty.setVisibility(View.GONE);
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (!selected.isEmpty()) {
            if (invoked) {
                clearSelection();
            }
            return false;
        }
        if (simpleActionBar.isSearchFieldVisible()) {
            if (invoked) {
                simpleActionBar.closeSearchField();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private void refresh() {
        if (list == null) {
            return;
        }
        long from = getStart(period, offset).getTimeInMillis();
        long to = getEnd();
        byChat.clear();
        Arrays.fill(counts, 0);
        for (Entry entry : entries) {
            if (entry.date < from || entry.date >= to) {
                continue;
            }
            counts[entry.type]++;
            if (peers.containsKey(entry.dialogId)) {
                Integer old = byChat.get(entry.dialogId);
                byChat.put(entry.dialogId, old == null ? 1 : old + 1);
            }
        }

        int total = 0;
        long visible = 0;
        CacheChart.SegmentSize[] segments = new CacheChart.SegmentSize[TYPES.length];
        for (int i = 0; i < TYPES.length; i++) {
            total += counts[i];
            if (!hidden[i]) {
                visible += counts[i];
            }
            segments[i] = CacheChart.SegmentSize.of(counts[i], !hidden[i]);
        }
        boolean empty = !loading && visible == 0;
        chart.setVisibility(empty ? View.GONE : View.VISIBLE);
        chartEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        chartEmpty.subtitle.setText(total == 0 ? getString(R.string.MessageStatsNothingSent) : getString(R.string.MessageStatsEnableTypes));
        if (!loading && !empty) {
            chart.setCenterTextSize(dp(visible > 99999 ? 30 : visible > 999 ? 36 : 44));
            chart.setSegments(visible, true, segments);
        }

        for (int i = 0; i < TYPES.length; i++) {
            int percent = Math.round(counts[i] * 100f / Math.max(1, total));
            String share = (counts[i] > 0 && percent == 0 ? "<1" : String.valueOf(percent)) + "%";
            cells[i].set(Theme.getColor(TYPE_COLORS[i]), share, String.valueOf(counts[i]), !loading && cells[i].isAttachedToWindow());
            cells[i].animate().alpha(hidden[i] ? 0.45f : 1f).setDuration(150).start();
        }

        periodView.setText(getPeriodTitle());
        setArrowEnabled(previousView, period != ALL);
        setArrowEnabled(nextView, period != ALL && offset < 0);
        list.adapter.update(true);
    }

    private boolean matchesFilter(long dialogId, int filter) {
        if (filter == 0) {
            return true;
        }
        TLObject peer = peers.get(dialogId);
        if (peer instanceof TLRPC.User) {
            return filter == (((TLRPC.User) peer).bot ? 4 : 1);
        }
        return peer instanceof TLRPC.Chat && filter == (ChatObject.isChannelAndNotMegaGroup((TLRPC.Chat) peer) ? 3 : 2);
    }

    private ArrayList<Long> sortByCount(HashMap<Long, Integer> map) {
        ArrayList<Long> sorted = new ArrayList<>(map.keySet());
        Collections.sort(sorted, (a, b) -> Integer.compare(map.get(b), map.get(a)));
        return sorted;
    }

    private ArrayList<Long> getTopChats() {
        long selfId = getUserConfig().getClientUserId();
        ArrayList<Long> result = new ArrayList<>();
        if (peers.containsKey(selfId) && matchesFilter(selfId, filter)) {
            result.add(selfId);
        }
        HashMap<Long, Integer> top = new HashMap<>();
        for (Long dialogId : pinned) {
            if (peers.containsKey(dialogId)) {
                Integer value = byChat.get(dialogId);
                top.put(dialogId, value == null ? 0 : value);
            }
        }
        for (Long dialogId : sortByCount(top)) {
            if (dialogId != selfId && matchesFilter(dialogId, filter)) {
                result.add(dialogId);
            }
        }
        for (Long dialogId : sortByCount(byChat)) {
            if (dialogId != selfId && !pinned.contains(dialogId) && matchesFilter(dialogId, filter)) {
                result.add(dialogId);
            }
        }
        return result;
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustomShadow(1, header));
        items.add(UItem.asHeader(getString(R.string.MessageStatsTypes)));
        for (int i = 0; i < TYPES.length; i++) {
            items.add(UItem.asCustom(100 + i, cells[i]));
        }
        items.add(UItem.asShadow(getString(R.string.MessageStatsLocalOnly)));

        items.add(UItem.asCustomShadow(3, filtersView));
        items.add(UItem.asHeader(getString(R.string.MessageStatsActiveChats)));

        ArrayList<Long> chats = getTopChats();
        int shown = Math.min(limit, chats.size());
        for (int i = 0; i < shown; i++) {
            long dialogId = chats.get(i);
            Integer value = byChat.get(dialogId);
            items.add(createChatItem(topCells, dialogId, value == null ? 0 : value, i < shown - 1, true));
        }
        if (chats.isEmpty()) {
            items.add(UItem.asShadow(loading ? getString(R.string.MessageStatsLoading) : getString(R.string.MessageStatsNoChats)));
            return;
        }
        if (shown < chats.size()) {
            items.add(UItem.asCustom(moreView, 72));
        }
        items.add(UItem.asShadow(null));
    }

    private void refreshSearch() {
        if (!searching) {
            return;
        }
        searchList.adapter.update(false);
        searchList.scrollToPosition(0);
    }

    private void fillSearchItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (!searching) {
            return;
        }
        HashMap<Long, Integer> all = new HashMap<>();
        for (Entry entry : entries) {
            if (peers.containsKey(entry.dialogId)) {
                Integer old = all.get(entry.dialogId);
                all.put(entry.dialogId, old == null ? 1 : old + 1);
            }
        }
        ArrayList<Long> found = new ArrayList<>();
        for (Long dialogId : sortByCount(all)) {
            if (found.size() < PAGE && matchesFilter(dialogId, searchFilter) && getName(dialogId).toLowerCase().contains(query)) {
                found.add(dialogId);
            }
        }
        searchEmpty.setVisibility(!loading && found.isEmpty() ? View.VISIBLE : View.GONE);
        if (found.isEmpty()) {
            return;
        }
        items.add(UItem.asGraySection(getString(R.string.MessageStatsChats)));
        for (int i = 0; i < found.size(); i++) {
            long dialogId = found.get(i);
            items.add(createChatItem(searchCells, dialogId, all.get(dialogId), i < found.size() - 1, false));
        }
    }

    private UItem createChatItem(HashMap<Long, ChatCell> cache, long dialogId, int messages, boolean divider, boolean selectable) {
        ChatCell cell = cache.get(dialogId);
        boolean created = cell == null;
        if (created) {
            cell = new ChatCell(getContext(), getResourceProvider());
            cell.setBackground(Theme.getSelectorDrawable(false));
            cell.setOnClickListener(v -> {
                if (selectable && !selected.isEmpty()) {
                    toggleSelected(dialogId);
                } else {
                    presentFragment(ChatActivity.of(dialogId));
                }
            });
            if (selectable) {
                cell.setOnLongClickListener(v -> {
                    toggleSelected(dialogId);
                    return true;
                });
            }
            cell.setId(View.generateViewId());
            cache.put(dialogId, cell);
        }
        boolean self = dialogId == getUserConfig().getClientUserId();
        cell.useSeparator = divider;
        cell.pinned = selectable && !self && pinned.contains(dialogId);
        cell.setData(peers.get(dialogId), null, getName(dialogId), formatPluralString("MessageStatsCount", messages), false, self);
        cell.setChecked(selectable && selected.contains(dialogId), !created);
        cell.invalidate();
        return UItem.asCustom(cell.getId(), cell);
    }

    private String getName(long dialogId) {
        if (dialogId == getUserConfig().getClientUserId()) {
            return getString(R.string.MessageStatsSavedMessages);
        }
        TLObject peer = peers.get(dialogId);
        if (peer instanceof TLRPC.User) {
            return UserObject.getUserName((TLRPC.User) peer);
        }
        return peer instanceof TLRPC.Chat ? ((TLRPC.Chat) peer).title : "";
    }
}
