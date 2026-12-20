package com.randommaxing.loadout;

import com.randommaxing.RandomMaxingConfig;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.engine.Skills;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.EnumID;
import net.runelite.api.EnumComposition;
import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.SpriteID;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetConfig;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.game.chatbox.ChatboxItemSearch;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.BankTagsService;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.TabSprites;
import net.runelite.client.util.ImageUtil;

/**
 * The dice tab in the bank. Clicking it shows the items for the current objective and, under a line, for
 * the bonus on show. In setup mode there is a box for every skill and bonus above the bank, and items are
 * dragged onto them like onto a tag tab.
 *
 * <p>The filtered view is RuneLite's own Bank Tags view, opened with a tag and layout kept only in memory:
 * the player withdraws real bank items as usual and no tag is ever saved. Nothing here withdraws, deposits
 * or rearranges an item. Everything runs on the client thread.
 */
@Slf4j
public class BankLoadoutTab
{
	/** Our tag. Bank Tags remembers it as the last open tab, like any other. */
	private static final String TAG = "random maxing";
	/**
	 * The hub plugin Bank Tag Layouts moves the items of every tag to its own places, ours too unless its layout
	 * is off for it. This is the mark its own "Delete layout" option leaves.
	 */
	private static final String LAYOUTS_GROUP = "banktaglayouts";
	private static final String LAYOUTS_KEY = "layout_" + TAG;
	private static final String LAYOUTS_OFF = "DISABLED";
	/** The view for the current objective; any other view is a box, named by its link. */
	private static final String NOW = "now";
	private static final Set<Integer> POUCHES = Set.of(ItemID.BH_RUNE_POUCH, ItemID.BH_RUNE_POUCH_TROUVER, ItemID.DIVINE_RUNE_POUCH,
		ItemID.DIVINE_RUNE_POUCH_TROUVER);
	private static final int[] POUCH_TYPES = {VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_TYPE_3,
		VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6};
	private static final int[] POUCH_AMOUNTS = {VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2,
		VarbitID.RUNE_POUCH_QUANTITY_3, VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6};
	private static final int DICE_SPRITE = -48210;
	private static final String INTRODUCED_KEY = "bankTabIntroduced";
	private static final int PLAIN_TAB = 195;
	private static final int PLAIN_TAB_ACTIVE = 196;

	private static final int BOX_W = 32;
	private static final int BOX_H = 30;
	private static final int GAP = 2;
	private static final int BAR_H = 18;
	/** Where the bank's items start, and the size of one spot. */
	private static final int ITEMS_X = 51;
	private static final int SPOT_W = 48;
	private static final int SPOT_H = 36;
	/** The line above a bonus, and the button on it that goes through the bonuses. */
	private static final int LINE_W = SPOT_W * LoadoutView.PER_ROW - 16;
	private static final int FLIP_W = 52;
	private static final int ORANGE = 0xFF981F;
	private static final int WHITE = 0xFFFFFF;
	private static final int GOLD = 0xFFC828;
	private static final int GREY = 0x9F9F9F;

	/** What the plugin tells the tab, and what the tab asks of it. */
	public interface Host
	{
		/** The loadouts, or null while logged out. */
		LoadoutState loadouts();

		/** The open bonuses, the main one first. */
		List<BonusObjective> bonuses();

		/** Skills of the main objective. */
		Collection<Skill> mainSkills();

		boolean showMain();

		boolean showBonus();

		/** Loadouts were changed here: save them and update the panel. */
		void changed();

		void chat(String message);
	}

	private final Client client;
	private final ItemManager itemManager;
	private final TagManager tagManager;
	private final BankTagsPlugin bankTags;
	private final PluginManager pluginManager;
	private final ConfigManager configManager;
	private final ChatboxPanelManager chatbox;
	private final ChatboxItemSearch itemSearch;

	private Host host;
	private boolean started;

	/** The player has been told what the dice tab is. */
	private boolean introduced;

	private Widget parent;
	private Widget diceBack;
	private Widget diceIcon;
	private List<String> diceActions;
	private final List<Widget> rects = new ArrayList<>();
	private final List<Widget> texts = new ArrayList<>();
	private final List<Widget> icons = new ArrayList<>();
	private int usedRects;
	private int usedTexts;
	private int usedIcons;
	/** Setup boxes by their widget's index: the link each is for. */
	private final Map<Integer, String> boxes = new HashMap<>();
	/** What our widgets over the items show now; null = nothing. */
	private Object drawn;
	private boolean arrowsHidden;
	/** The bank window is new, so a remembered view of ours still has to be opened properly. */
	private boolean justOpened;

	/** How far the bank's items are moved down to make room for the boxes, and what that looks like. */
	private int lowered;
	private int loweredY;
	private int loweredHeight;
	private int gameY;
	private int gameHeight;

	/** On until the player says they're done, even when the bank closes in between. */
	private boolean setup;
	/** In setup with no box open the bank's items are hidden, until the player asks for them or goes to a tab. */
	private boolean wholeBank;
	private String setupTab;
	/** The box opened last: items dropped on the dice go there. */
	private String lastBox;
	private boolean itemsHidden;
	/** {@link #NOW}, a box's link, or null when our view isn't open. */
	private String view;
	private LoadoutView content;
	/** The open bonuses, in the order they show, and the id of the only one to show (null = all of them). */
	private List<BonusObjective> bonuses = Collections.emptyList();
	private String onlyBonus;
	private List<Integer> spots = Collections.emptyList();
	/** Loadout item to the bank item standing for it. */
	private Map<Integer, Integer> shown = Collections.emptyMap();
	private Set<Integer> visible = Collections.emptySet();
	private int checkedTick = -1;
	/** The item held by the mouse in setup, or -1. */
	private int dragItem = -1;
	private int dragFrom;
	private boolean dragBank;
	private boolean dragSeen;

	/** What the player has in the bank, inventory and worn, counted at most once per game tick. */
	private Map<Integer, Integer> owned = Collections.emptyMap();
	private int ownedTick = -1;

	@Inject
	BankLoadoutTab(Client client, ItemManager itemManager, TagManager tagManager, BankTagsService bankTags,
		PluginManager pluginManager, ConfigManager configManager, ChatboxPanelManager chatbox, ChatboxItemSearch itemSearch)
	{
		this.client = client;
		this.itemManager = itemManager;
		this.tagManager = tagManager;
		// RuneLite shares the running Bank Tags plugin as its service; opening a view with our own layout is on the plugin.
		this.bankTags = (BankTagsPlugin) bankTags;
		this.pluginManager = pluginManager;
		this.configManager = configManager;
		this.chatbox = chatbox;
		this.itemSearch = itemSearch;
	}

	public boolean isStarted()
	{
		return started;
	}

	public void start(Host host, BufferedImage dice)
	{
		this.host = host;
		started = true;
		client.getSpriteOverrides().put(DICE_SPRITE, ImageUtil.getImageSpritePixels(dice, client));
		tagManager.registerTag(TAG, item -> visible.contains(itemManager.canonicalize(item)));
	}

	public void stop()
	{
		if (!started)
		{
			return;
		}
		setup = false;
		close();
		removeWidgets();
		tagManager.unregisterTag(TAG);
		client.getSpriteOverrides().remove(DICE_SPRITE);
		client.getWidgetSpriteCache().reset();
		// Bank Tags remembers the last open tab. Ours is going away, so the next bank must not open on it.
		if (TAG.equals(configManager.getConfiguration(BankTagsPlugin.CONFIG_GROUP, "tab")))
		{
			configManager.unsetConfiguration(BankTagsPlugin.CONFIG_GROUP, "tab");
		}
		if (LAYOUTS_OFF.equals(configManager.getConfiguration(LAYOUTS_GROUP, LAYOUTS_KEY)))
		{
			configManager.unsetConfiguration(LAYOUTS_GROUP, LAYOUTS_KEY);
		}
		started = false;
	}

	/** Keeps Bank Tag Layouts, when the player has it, from rearranging our tab. Its other tabs aren't touched. */
	private void keepOurLayout()
	{
		if (configManager.getConfiguration(LAYOUTS_GROUP, "layoutEnabledByDefault") != null
			&& !LAYOUTS_OFF.equals(configManager.getConfiguration(LAYOUTS_GROUP, LAYOUTS_KEY)))
		{
			configManager.setConfiguration(LAYOUTS_GROUP, LAYOUTS_KEY, LAYOUTS_OFF);
		}
	}

	private boolean bankTagsOn()
	{
		return pluginManager.isPluginActive(bankTags);
	}

	private boolean isOpen()
	{
		return bankTagsOn() && TAG.equals(bankTags.getActiveTag());
	}

	/** Back to the whole bank, if our view is open. */
	private void close()
	{
		if (isOpen())
		{
			bankTags.closeBankTag();
		}
		forgetView();
	}

	private void forgetView()
	{
		view = null;
		content = null;
		spots = Collections.emptyList();
		shown = Collections.emptyMap();
		visible = Collections.emptySet();
	}

	// ---------------------------------------------------------------- every frame while the bank is open

	/** Keeps the dice, boxes and view in step with the bank. Cheap when nothing changed. */
	public void tick()
	{
		tick(true);
	}

	/** The game just drew the bank: move things into place before it's seen. No view may open until it's done. */
	public void onBankDrawn()
	{
		tick(false);
	}

	private void tick(boolean mayOpen)
	{
		if (!started)
		{
			return;
		}
		Widget universe = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		Widget column = client.getWidget(InterfaceID.Bankmain.ITEMS_CONTAINER);
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		LoadoutState st = host.loadouts();
		if (universe == null)
		{
			if (parent != null)
			{
				// The bank closed: the game has thrown its widgets away.
				forgetWidgets();
				forgetView();
			}
			return;
		}
		if (universe.isHidden() || column == null || items == null)
		{
			return;
		}
		if (st == null)
		{
			if (parent != null)
			{
				setup = false;
				close();
				removeWidgets();
			}
			return;
		}
		if (ensureDice(universe))
		{
			justOpened = true;
		}
		if (mayOpen)
		{
			followDrag(items);
			if (isOpen())
			{
				if (setup && view == null)
				{
					// Back in setup after the bank closed: start from the icons.
					close();
				}
				else if (view == null || justOpened)
				{
					// Bank Tags reopened the tab that was open last time, but it doesn't know our items.
					open(setup && view != null ? view : NOW);
				}
				else if (checkedTick != client.getTickCount())
				{
					checkedTick = client.getTickCount();
					if (!spots.equals(resolve()))
					{
						// The objective, the bonus, a loadout or the bank changed.
						relayout(items);
					}
				}
			}
			else if (view != null)
			{
				// The player went to another tab.
				forgetView();
			}
			justOpened = false;
		}
		placeDice(universe, column, view != null || setup);
		draw(universe, column, items, st);
		Widget bar = client.getWidget(InterfaceID.Bankmain.TITLE);
		String title = title();
		if (title != null && bar != null && !title.equals(bar.getText()))
		{
			bar.setText(title);
		}
	}

	private String title()
	{
		if (view == null || !isOpen())
		{
			return setup ? "Random Maxing setup" : null;
		}
		return NOW.equals(view) ? "Random Maxing" : LoadoutLinks.describe(view);
	}

	/** Makes the dice if this bank window doesn't have it yet; returns true if it was made. */
	private boolean ensureDice(Widget universe)
	{
		Widget[] children = universe.getDynamicChildren();
		if (parent != null && children != null && Arrays.asList(children).contains(diceIcon))
		{
			return false;
		}
		forgetWidgets();
		parent = universe;
		diceBack = universe.createChild(-1, WidgetType.GRAPHIC);
		diceBack.setHasListener(true);
		diceBack.setNoClickThrough(true);
		diceBack.setName("<col=ff981f>Random Maxing</col>");
		diceBack.setOnOpListener((JavaScriptCallback) e -> onDice(e.getOp() - 1));
		diceIcon = universe.createChild(-1, WidgetType.GRAPHIC);
		diceIcon.setSpriteId(DICE_SPRITE);
		return true;
	}

	private void forgetWidgets()
	{
		parent = null;
		diceBack = null;
		diceIcon = null;
		diceActions = null;
		rects.clear();
		texts.clear();
		icons.clear();
		boxes.clear();
		usedRects = 0;
		usedTexts = 0;
		usedIcons = 0;
		drawn = null;
		arrowsHidden = false;
		dragItem = -1;
		itemsHidden = false;
		setupTab = null;
		lowered = 0;
	}

	private void removeWidgets()
	{
		if (parent == null)
		{
			return;
		}
		Widget column = client.getWidget(InterfaceID.Bankmain.ITEMS_CONTAINER);
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (column != null)
		{
			restoreColumn(column);
		}
		if (items != null)
		{
			lower(items, 0);
			hideItems(items, false);
		}
		diceBack.setHidden(true);
		diceIcon.setHidden(true);
		hideDrawn();
		forgetWidgets();
	}

	// ---------------------------------------------------------------- the dice

	private void placeDice(Widget universe, Widget column, boolean active)
	{
		int y = makeRoom(column);
		diceBack.setHidden(y < 0);
		if (y >= 0 && !introduced)
		{
			introduce();
		}
		diceIcon.setHidden(y < 0);
		if (y < 0)
		{
			return;
		}
		Point at = offset(universe, column);
		boolean tagSprites = client.getSpriteOverrides().containsKey(TabSprites.TAB_BACKGROUND.getSpriteId());
		int sprite = tagSprites ? (active ? TabSprites.TAB_BACKGROUND_ACTIVE : TabSprites.TAB_BACKGROUND).getSpriteId()
			: active ? PLAIN_TAB_ACTIVE : PLAIN_TAB;
		if (diceBack.getSpriteId() != sprite)
		{
			diceBack.setSpriteId(sprite);
		}
		place(diceBack, at.getX() + 1, at.getY() + y, 39, 40);
		place(diceIcon, at.getX() + 4, at.getY() + y + 4, 32, 32);
		List<String> actions = setup ? Collections.singletonList("Done setting up")
			: Arrays.asList(view == null ? "Show my items" : "Show the whole bank", "Set up");
		if (!actions.equals(diceActions))
		{
			diceBack.clearActions();
			for (int i = 0; i < actions.size(); i++)
			{
				diceBack.setAction(i + 1, actions.get(i));
			}
			diceActions = actions;
		}
	}

	private void onDice(int action)
	{
		log.debug("Random Maxing: dice action {}, setup {}, view {}", action, setup, view);
		if (host.loadouts() == null || !ready())
		{
			return;
		}
		if (setup)
		{
			setup = false;
			open(NOW);
		}
		else if (action == 2)
		{
			close();
			setup = true;
			wholeBank = false;
			setupTab = null;
		}
		else if (view != null)
		{
			close();
		}
		else
		{
			open(NOW);
		}
	}

	private static Point offset(Widget universe, Widget w)
	{
		// Added up from the layout: the place on the canvas is only brought up to date when a widget is drawn,
		// which never happens to hidden items.
		int x = 0;
		int y = 0;
		for (Widget p = w; p != null; p = p.getParent())
		{
			if (p.getId() == universe.getId())
			{
				return new Point(x, y);
			}
			x += p.getRelativeX();
			y += p.getRelativeY();
		}
		Point a = universe.getCanvasLocation();
		Point b = w.getCanvasLocation();
		return new Point(b.getX() - a.getX(), b.getY() - a.getY());
	}

	private static void place(Widget w, int x, int y, int width, int height)
	{
		if (w.getOriginalX() == x && w.getOriginalY() == y && w.getOriginalWidth() == width && w.getOriginalHeight() == height)
		{
			return;
		}
		w.setOriginalX(x);
		w.setOriginalY(y);
		w.setOriginalWidth(width);
		w.setOriginalHeight(height);
		w.revalidate();
	}

	/**
	 * Moves the tag tabs down one spot on screen, if there are any, and returns the dice's y (-1 = scrolled
	 * away). Only where they are drawn changes: Bank Tags puts them back itself each time it draws the column,
	 * which is also how this notices they need moving again.
	 */
	private int makeRoom(Widget column)
	{
		Widget[] c = column.getChildren();
		if (!isTagColumn(c))
		{
			note("no tag tabs", c, -1, 0);
			return TabColumn.TOP;
		}
		int tabs = (c.length - 4) / 2;
		int spots = c[0].getOriginalHeight() / TabColumn.SPOT;
		int first = -1;
		for (int i = 0; i < tabs && first < 0; i++)
		{
			Widget w = c[4 + i * 2];
			if (w != null && !w.isSelfHidden())
			{
				first = i;
			}
		}
		TabColumn t = TabColumn.of(tabs, spots, Math.max(0, first));
		hideArrows(c, t.hideArrows);
		note("tag tabs", c, first, t.shift);
		// A tab in the dice's spot means Bank Tags has drawn the column since it was last moved.
		if (first < 0 || t.shift == 0 || c[4 + first * 2].getOriginalY() >= TabColumn.TOP + t.shift)
		{
			return t.diceY;
		}
		for (int i = first; i < tabs; i++)
		{
			Widget back = c[4 + i * 2];
			Widget icon = c[5 + i * 2];
			if (back == null || icon == null || back.isSelfHidden())
			{
				continue;
			}
			int y = TabColumn.TOP + (i - first) * TabColumn.SPOT + t.shift;
			boolean off = y > t.lastY;
			back.setOriginalY(y);
			back.setHidden(off);
			back.revalidate();
			icon.setOriginalY(y + 4);
			icon.setHidden(off);
			icon.revalidate();
		}
		return t.diceY;
	}

	private String noted;

	/** One line in the debug log each time the column looks different. */
	private void note(String what, Widget[] c, int first, int shift)
	{
		if (!log.isDebugEnabled())
		{
			return;
		}
		String s = what + ": " + (c == null ? "none" : c.length + " children, first shown " + first + ", move by " + shift + ", "
			+ Arrays.stream(c).limit(8).map(w -> w == null ? "-" : w.getSpriteId() + "@" + w.getOriginalY() + "/" + w.getRelativeY()
			+ (w.isSelfHidden() ? "h" : "")).collect(Collectors.joining(" ")));
		if (!s.equals(noted))
		{
			noted = s;
			log.debug("Random Maxing: bank column, {}", s);
		}
	}

	/** Bank Tags' own four widgets (scroll area, two arrows, new tab) come first, then two per tab. */
	private static boolean isTagColumn(Widget[] c)
	{
		return c != null && c.length >= 4 && c[0] != null && c[1] != null && c[2] != null
			&& c[0].getOriginalY() == TabColumn.AREA && c[0].getOriginalHeight() >= TabColumn.SPOT;
	}

	private void hideArrows(Widget[] c, boolean hide)
	{
		if (hide != arrowsHidden)
		{
			c[1].setHidden(hide);
			c[2].setHidden(hide);
			arrowsHidden = hide;
		}
	}

	/** Says once, the first time the dice shows, what it is and where to turn it off. */
	private void introduce()
	{
		introduced = true;
		if (configManager.getConfiguration(RandomMaxingConfig.GROUP, INTRODUCED_KEY) == null)
		{
			configManager.setConfiguration(RandomMaxingConfig.GROUP, INTRODUCED_KEY, true);
			host.chat("New: the dice tab in your bank shows what to bring. Don't want it? Turn off \"Dice tab in my bank\" in the Settings tab.");
		}
	}

	/** Puts the tag tabs back where Bank Tags drew them. */
	private void restoreColumn(Widget column)
	{
		Widget[] c = column.getChildren();
		if (!isTagColumn(c))
		{
			return;
		}
		hideArrows(c, false);
		int tabs = (c.length - 4) / 2;
		int spots = c[0].getOriginalHeight() / TabColumn.SPOT;
		if (tabs == 0 || c[4] == null || c[4].isSelfHidden() || c[4].getOriginalY() == TabColumn.TOP)
		{
			return;
		}
		for (int i = 0; i < Math.min(tabs, spots); i++)
		{
			Widget back = c[4 + i * 2];
			Widget icon = c[5 + i * 2];
			if (back != null && icon != null)
			{
				back.setOriginalY(TabColumn.TOP + i * TabColumn.SPOT);
				back.setHidden(false);
				back.revalidate();
				icon.setOriginalY(TabColumn.TOP + i * TabColumn.SPOT + 4);
				icon.setHidden(false);
				icon.revalidate();
			}
		}
	}

	// ---------------------------------------------------------------- the view

	private boolean ready()
	{
		if (bankTagsOn())
		{
			return true;
		}
		host.chat("The bank tab needs RuneLite's Bank Tags plugin. Turn it on in RuneLite's plugin list.");
		return false;
	}

	private void open(String what)
	{
		if (host.loadouts() == null || !ready())
		{
			return;
		}
		if (!what.equals(view))
		{
			forgetView();
		}
		view = what;
		spots = resolve();
		// Only the items in the layout: Bank Tags would save any extra ones it finds as a new layout.
		visible = new HashSet<>(spots);
		visible.remove(-1);
		Layout layout = new Layout(TAG);
		for (int i = 0; i < spots.size(); i++)
		{
			if (spots.get(i) > 0)
			{
				layout.setItemAtPos(spots.get(i), i);
			}
		}
		client.setVarbit(VarbitID.BANK_CURRENTTAB, 0);
		keepOurLayout();
		bankTags.openTag(TAG, layout, BankTagsService.OPTION_HIDE_TAG_NAME);
	}

	/** Puts new items or places in the open view without reopening it, which would flash and reset the chat box. */
	private void relayout(Widget items)
	{
		Layout layout = bankTags.getActiveLayout();
		Object[] redraw = items.getOnInvTransmitListener();
		if (layout == null || redraw == null)
		{
			open(view);
			return;
		}
		spots = resolve();
		visible = new HashSet<>(spots);
		visible.remove(-1);
		for (int i = 0; i < Math.max(layout.getLayout().length, spots.size()); i++)
		{
			layout.setItemAtPos(i < spots.size() ? spots.get(i) : -1, i);
		}
		client.runScript(redraw);
	}

	/**
	 * Shows a move the moment the item is let go, before the bank is redrawn: otherwise it's seen back in its old
	 * spot first. No scripts here, only places.
	 */
	private void showMoved(Widget items)
	{
		List<Integer> to = resolve();
		Set<Integer> taken = new HashSet<>();
		for (int i = 0; i < spots.size(); i++)
		{
			int item = spots.get(i);
			if (item <= 0 || (i < to.size() && to.get(i) == item))
			{
				continue;
			}
			// With the same item in several spots, one that's new for it.
			int spot = 0;
			while (spot < to.size() && (to.get(spot) != item || (spot < spots.size() && spots.get(spot) == item) || taken.contains(spot)))
			{
				spot++;
			}
			Widget w = spot == to.size() ? null : items.getChild(i);
			if (w != null)
			{
				taken.add(spot);
				w.setOriginalX(ITEMS_X + spot % LoadoutView.PER_ROW * SPOT_W);
				w.setOriginalY(spot / LoadoutView.PER_ROW * SPOT_H);
				w.revalidate();
			}
		}
	}

	/** Works out the items of the open view, and the bank item in each spot. */
	private List<Integer> resolve()
	{
		LoadoutState st = host.loadouts();
		if (NOW.equals(view))
		{
			List<BonusObjective> open = new ArrayList<>(host.showBonus() ? host.bonuses() : Collections.emptyList());
			if (open.stream().allMatch(b -> LoadoutLinks.forBonus(st, b).stream().allMatch(l -> l.getItems().isEmpty())))
			{
				// Bonus items aren't used at all: no lines for them.
				open.clear();
			}
			bonuses = open;
			if (open.stream().noneMatch(b -> b.getId() != null && b.getId().equals(onlyBonus)))
			{
				// It's finished or snoozed: back to all of them.
				onlyBonus = null;
			}
			content = LoadoutView.ofAll(host.showMain() ? LoadoutLinks.forSkills(st, host.mainSkills()) : Collections.emptyList(),
				open.stream().map(b -> onlyBonus == null || onlyBonus.equals(b.getId()) ? LoadoutLinks.forBonus(st, b) : null).collect(Collectors.toList()));
		}
		else
		{
			Loadout box = st.box(view);
			content = LoadoutView.of(box == null ? Collections.emptyList() : Collections.singleton(box), Collections.emptyList());
		}
		Map<Integer, Integer> bank = owned();
		Map<Integer, Integer> now = new HashMap<>();
		List<Integer> out = content.spots(i ->
		{
			int item = LoadoutStock.shown(i, bank, BankLoadoutTab::versions);
			Integer before = shown.get(i.getId());
			// Withdrew the last one: its spot stays as it is.
			item = before != null && bank.getOrDefault(item, 0) == 0 ? before : item;
			now.put(i.getId(), item);
			return item;
		});
		shown = now;
		return out;
	}

	public void onBankChanged()
	{
		ownedTick = -1;
		checkedTick = -1;
	}

	/** Loadouts changed, here or in the side panel: look again on the next frame. */
	public void refresh()
	{
		checkedTick = -1;
	}

	private static Collection<Integer> versions(int id)
	{
		return ItemVariationMapping.getVariations(ItemVariationMapping.map(id));
	}

	/** Items in a container by normal id (notes count as the item, placeholders as none). */
	private Map<Integer, Integer> count(int container)
	{
		Map<Integer, Integer> out = new LinkedHashMap<>();
		ItemContainer c = client.getItemContainer(container);
		if (c != null)
		{
			for (Item i : c.getItems())
			{
				if (i.getId() > 0 && i.getQuantity() > 0 && itemManager.getItemComposition(i.getId()).getPlaceholderTemplateId() == -1)
				{
					out.merge(itemManager.canonicalize(i.getId()), i.getQuantity(), Integer::sum);
				}
			}
		}
		return out;
	}

	/** What's in the bank, counted once a tick. */
	private Map<Integer, Integer> owned()
	{
		if (ownedTick != client.getTickCount())
		{
			owned = count(InventoryID.BANK);
			ownedTick = client.getTickCount();
		}
		return owned;
	}

	/** The loadout item a bank item in a spot of the view stands for, or null. */
	LoadoutItem itemOnView(int bankItem, int spot)
	{
		LoadoutView v = content;
		if (!started || view == null || v == null)
		{
			return null;
		}
		Integer id = itemManager.canonicalize(bankItem);
		for (LoadoutItem i : v.itemsAt(spot))
		{
			if (id.equals(shown.get(i.getId())))
			{
				return i;
			}
		}
		return null;
	}

	// ---------------------------------------------------------------- what's drawn over the bank

	private void draw(Widget universe, Widget column, Widget items, LoadoutState st)
	{
		int width = Math.max(SPOT_W * LoadoutView.PER_ROW, items.getWidth() - ITEMS_X);
		int perRow = width / (BOX_W + GAP);
		lower(items, setup ? setupHeight(perRow) : 0);
		boolean hide = hidesItems();
		hideItems(items, hide);
		Point at = offset(universe, items);
		int x = at.getX() + ITEMS_X;
		int top = at.getY() - lowered;
		boolean now = !setup && NOW.equals(view) && content != null;
		// The lines in sight: their place, and the bonus under each.
		Map<Integer, Integer> lines = new LinkedHashMap<>();
		if (now)
		{
			for (LoadoutView.Section s : content.sections())
			{
				int lineY = at.getY() + s.line * SPOT_H - items.getScrollY();
				if (s.index < bonuses.size() && lineY >= at.getY() && lineY + SPOT_H <= at.getY() + items.getHeight())
				{
					lines.put(lineY, s.index);
				}
			}
		}

		List<Object> look = new ArrayList<>(Arrays.asList(setup, hide, view, x, top, width, lines, onlyBonus,
			now && content.isEmpty(), now ? new HashSet<>(host.mainSkills()) : null,
			now ? bonuses.stream().map(BankLoadoutTab::name).collect(Collectors.toList()) : null));
		if (setup)
		{
			st.getLoadouts().forEach(l -> look.add(l.copy()));
		}
		if (look.equals(drawn))
		{
			return;
		}
		hideDrawn();
		drawn = look;
		log.debug("Random Maxing: drawing setup {}, view {}, at {},{} width {}, window {}x{}", setup, view, x, top, width,
			universe.getWidth(), universe.getHeight());
		if (setup)
		{
			drawSetup(st, x, top, width, perRow);
			if (hide)
			{
				text("Click an icon to set up its items.", x, at.getY() + 24, width, 16, WHITE, FontID.PLAIN_12)
					.setXTextAlignment(WidgetTextAlignment.CENTER);
				text("Or right-click one to add your inventory and gear.", x, at.getY() + 42, width, 16, GREY, FontID.PLAIN_12)
					.setXTextAlignment(WidgetTextAlignment.CENTER);
			}
		}
		else if (now && content.isEmpty() && content.sections().isEmpty())
		{
			String skills = host.mainSkills().stream().map(Skill::getName).collect(Collectors.joining(" or "));
			text("Nothing set up for " + (skills.isEmpty() ? "this objective" : skills) + " yet. Right-click the dice and choose Set up.",
				x, at.getY() + 10, width, SPOT_H, WHITE, FontID.PLAIN_12);
		}
		else
		{
			int first = now && !content.sections().isEmpty() ? content.sections().get(0).index : -1;
			lines.forEach((lineY, index) ->
			{
				Widget w = next(rects, usedRects++, WidgetType.RECTANGLE);
				w.setFilled(true);
				w.setTextColor(ORANGE);
				w.setOpacity(120);
				place(w, x, lineY + 10, LINE_W, 1);
				boolean none = content.sections().stream().anyMatch(s -> s.index == index && s.isEmpty());
				text("Bonus: " + name(bonuses.get(index)) + (none ? " (no items set up yet)" : ""), x, lineY + 14, LINE_W - FLIP_W, 16, ORANGE, FontID.PLAIN_12);
				if (index == first && bonuses.size() > 1)
				{
					flipButton(x + LINE_W - FLIP_W, lineY + 14);
				}
			});
		}
	}

	/** "Herb + birdhouse run" */
	private static String name(BonusObjective b)
	{
		return b.getTitle().split(": ")[0];
	}

	/** Goes through the bonuses: all of them, then each by itself. Right-click to pick one. */
	private void flipButton(int x, int y)
	{
		int at = -1;
		for (int i = 0; i < bonuses.size(); i++)
		{
			at = bonuses.get(i).getId() != null && bonuses.get(i).getId().equals(onlyBonus) ? i : at;
		}
		int next = at + 1 < bonuses.size() ? at + 1 : -1;
		List<String> options = new ArrayList<>();
		options.add(next < 0 ? "Show all bonuses" : "Show only " + name(bonuses.get(next)));
		List<Integer> picks = new ArrayList<>(Collections.singletonList(next));
		for (int i = -1; i < bonuses.size() && options.size() < 9; i++)
		{
			if (i != next && i != at)
			{
				options.add(i < 0 ? "Show all bonuses" : "Show only " + name(bonuses.get(i)));
				picks.add(i);
			}
		}
		Widget w = next(rects, usedRects++, WidgetType.RECTANGLE);
		w.setFilled(true);
		w.setTextColor(WHITE);
		w.setOpacity(225);
		w.setNoClickThrough(true);
		w.setName("");
		List<BonusObjective> shownNow = bonuses;
		actions(w, n ->
		{
			if (n >= 0 && n < picks.size())
			{
				onlyBonus = picks.get(n) < 0 ? null : shownNow.get(picks.get(n)).getId();
				refresh();
			}
		}, options.toArray(new String[0]));
		place(w, x, y, FLIP_W, 16);
		text(at < 0 ? "All " + bonuses.size() : (at + 1) + " of " + bonuses.size(), x, y, FLIP_W, 16, WHITE, FontID.PLAIN_11)
			.setXTextAlignment(WidgetTextAlignment.CENTER);
	}

	/** True in setup with no box open, unless the player wants to see the bank to drag things from it. */
	private boolean hidesItems()
	{
		if (!setup || view != null)
		{
			setupTab = null;
			return false;
		}
		String tab = bankTags.getActiveTag() + "/" + client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
		if (setupTab != null && !setupTab.equals(tab))
		{
			wholeBank = true;
		}
		setupTab = tab;
		return !wholeBank;
	}

	/** Only on screen, and only shown again if it was hidden here. */
	private void hideItems(Widget items, boolean hide)
	{
		if (hide && !items.isHidden())
		{
			items.setHidden(true);
			itemsHidden = true;
		}
		else if (!hide && itemsHidden)
		{
			items.setHidden(false);
			itemsHidden = false;
		}
	}

	private static int rows(int boxes, int perRow)
	{
		return (boxes + perRow - 1) / perRow;
	}

	private static int setupHeight(int perRow)
	{
		return BAR_H + (rows(Skills.TRAINABLE.size(), perRow) + rows(LoadoutLinks.offered().size(), perRow)) * (BOX_H + GAP) + 8;
	}

	/** Skills, a line, bonuses. */
	private void drawSetup(LoadoutState st, int x, int y, int width, int perRow)
	{
		Loadout open = view == null ? null : st.box(view);
		text(view == null ? (wholeBank ? "Drag items onto an icon" + (lastBox == null ? "" : ", or the dice for " + LoadoutLinks.describe(lastBox)) : "Pick a skill or bonus") : LoadoutLinks.describe(view)
			+ ((open == null || open.getItems().isEmpty()) ? ": nothing yet" : ""), x, y + 1, width - (view == null ? 136 : 298), BAR_H - 2,
			view == null ? WHITE : GOLD, FontID.PLAIN_11);
		if (view != null)
		{
			String link = view;
			button("Add inventory + gear", x + width - 168, y, 118, () -> importInto(link, true, true));
			if (open != null && !open.getItems().isEmpty())
			{
				button("Clear", x + width - 296, y, 40, () -> onBox(link, 6));
			}
			button("Show my bank", x + width - 254, y, 84, () ->
			{
				wholeBank = true;
				close();
			});
		}
		else
		{
			button(wholeBank ? "Hide my bank" : "Show my bank", x + width - 134, y, 84, () -> wholeBank = !wholeBank);
		}
		button("Done", x + width - 46, y, 44, () -> onDice(1));
		y += BAR_H;
		int n = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			box(st, LoadoutLinks.skill(s), skillIcon(s), -1, x + n % perRow * (BOX_W + GAP), y + n / perRow * (BOX_H + GAP));
			n++;
		}
		y += rows(n, perRow) * (BOX_H + GAP) + 2;
		Widget line = next(rects, usedRects++, WidgetType.RECTANGLE);
		line.setFilled(true);
		line.setTextColor(ORANGE);
		line.setOpacity(120);
		place(line, x, y, perRow * (BOX_W + GAP) - GAP, 1);
		y += 3;
		n = 0;
		for (BonusKind k : LoadoutLinks.offered())
		{
			box(st, LoadoutLinks.bonus(k), -1, bonusIcon(k), x + n % perRow * (BOX_W + GAP), y + n / perRow * (BOX_H + GAP));
			n++;
		}
	}

	/** One skill or bonus: bright when it has items, gold when it's the one being looked at. */
	private void box(LoadoutState st, String link, int sprite, int item, int x, int y)
	{
		Loadout l = st.box(link);
		boolean filled = l != null && !l.getItems().isEmpty();
		boolean open = link.equals(view);
		Widget w = next(rects, usedRects++, WidgetType.RECTANGLE);
		w.setFilled(true);
		w.setTextColor(open ? GOLD : filled ? ORANGE : 0);
		w.setOpacity(open ? 110 : filled ? 180 : 190);
		w.setNoClickThrough(true);
		w.setClickMask(w.getClickMask() | WidgetConfig.DRAG_ON);
		w.setName("<col=ff9040>" + LoadoutLinks.describe(link) + "</col>");
		actions(w, e -> onBox(link, e), open ? "Show the whole bank" : "Show items", "Add inventory + gear", "Add inventory", "Add gear",
			"Find an item", filled ? "Clear" : null);
		place(w, x, y, BOX_W, BOX_H);
		boxes.put(w.getIndex(), link);

		Widget icon = next(icons, usedIcons++, WidgetType.GRAPHIC);
		icon.setSpriteId(sprite);
		icon.setItemId(item);
		icon.setItemQuantity(1);
		icon.setItemQuantityMode(0);
		icon.setOpacity(filled || open ? 0 : 120);
		if (item > 0)
		{
			place(icon, x - 1, y - 1, 36, 32);
		}
		else
		{
			place(icon, x + 4, y + 3, 25, 25);
		}
	}

	private static int skillIcon(Skill s)
	{
		switch (s)
		{
			case ATTACK:
				return SpriteID.SKILL_ATTACK;
			case STRENGTH:
				return SpriteID.SKILL_STRENGTH;
			case DEFENCE:
				return SpriteID.SKILL_DEFENCE;
			case RANGED:
				return SpriteID.SKILL_RANGED;
			case PRAYER:
				return SpriteID.SKILL_PRAYER;
			case MAGIC:
				return SpriteID.SKILL_MAGIC;
			case HITPOINTS:
				return SpriteID.SKILL_HITPOINTS;
			case AGILITY:
				return SpriteID.SKILL_AGILITY;
			case HERBLORE:
				return SpriteID.SKILL_HERBLORE;
			case THIEVING:
				return SpriteID.SKILL_THIEVING;
			case CRAFTING:
				return SpriteID.SKILL_CRAFTING;
			case FLETCHING:
				return SpriteID.SKILL_FLETCHING;
			case MINING:
				return SpriteID.SKILL_MINING;
			case SMITHING:
				return SpriteID.SKILL_SMITHING;
			case FISHING:
				return SpriteID.SKILL_FISHING;
			case COOKING:
				return SpriteID.SKILL_COOKING;
			case FIREMAKING:
				return SpriteID.SKILL_FIREMAKING;
			case WOODCUTTING:
				return SpriteID.SKILL_WOODCUTTING;
			case RUNECRAFT:
				return SpriteID.SKILL_RUNECRAFT;
			case SLAYER:
				return SpriteID.SKILL_SLAYER;
			case FARMING:
				return SpriteID.SKILL_FARMING;
			case HUNTER:
				return SpriteID.SKILL_HUNTER;
			case CONSTRUCTION:
				return SpriteID.SKILL_CONSTRUCTION;
			case SAILING:
				return net.runelite.api.gameval.SpriteID.Staticons2.SAILING;
			default:
				return SpriteID.SKILL_TOTAL;
		}
	}

	private static int bonusIcon(BonusKind k)
	{
		switch (k)
		{
			case HERB_RUN:
				return ItemID.RANARR_WEED;
			case TREE_RUN:
				return ItemID.YEW_LOGS;
			case FRUIT_TREE_RUN:
				return ItemID.PAPAYA;
			case BIRDHOUSE_RUN:
				return ItemID.BIRDHOUSE_NORMAL;
			case HESPORI_RUN:
				return ItemID.HESPORI_SEED;
			case FARM_CONTRACT:
				return ItemID.SEEDBOX;
			case GUILD_PATCHES:
				return ItemID.SPADE;
			case FARM_AND_BIRDHOUSE:
				return ItemID.BIRDHOUSE_OAK;
			case RAID:
				return ItemID.TWISTED_BOW;
			case COMBAT_TASK:
				return ItemID.ABYSSAL_WHIP;
			default:
				return ItemID.SKILLCAPE_QP;
		}
	}

	/**
	 * Moves the bank's items down to make room above them, or back for 0. A redraw of the bank can put back
	 * the height, the place, both or neither, so each is followed on its own and always set from the game's value.
	 */
	private void lower(Widget items, int by)
	{
		boolean sameY = lowered > 0 && items.getOriginalY() == loweredY;
		boolean sameHeight = lowered > 0 && items.getOriginalHeight() == loweredHeight;
		if (by == lowered && (by == 0 || (sameY && sameHeight)))
		{
			return;
		}
		gameY = sameY ? gameY : items.getOriginalY();
		gameHeight = sameHeight ? gameHeight : items.getOriginalHeight();
		items.setOriginalY(gameY);
		items.setOriginalHeight(gameHeight);
		items.revalidate();
		if (by > 0)
		{
			int top = items.getRelativeY() + by;
			// The height is either a size, or how much shorter it is than the window.
			items.setOriginalHeight(gameHeight + (items.getHeightMode() == WidgetSizeMode.MINUS ? by : -by));
			items.revalidate();
			// The place can be measured from the top, the middle or the bottom of the window, so go by where it ended up.
			int off = top - items.getRelativeY();
			if (off != 0)
			{
				items.setOriginalY(gameY + (items.getYPositionMode() == WidgetPositionMode.ABSOLUTE_BOTTOM ? -off : off));
				items.revalidate();
			}
			log.debug("Random Maxing: items moved to {} (wanted {}), height {}, from y {} height {}, modes {} {}", items.getRelativeY(),
				top, items.getHeight(), gameY, gameHeight, items.getYPositionMode(), items.getHeightMode());
		}
		items.revalidateScroll();
		lowered = by;
		loweredY = items.getOriginalY();
		loweredHeight = items.getOriginalHeight();
	}

	private void button(String label, int x, int y, int width, Runnable run)
	{
		Widget w = next(rects, usedRects++, WidgetType.RECTANGLE);
		w.setFilled(true);
		w.setTextColor(WHITE);
		w.setOpacity(225);
		w.setNoClickThrough(true);
		w.setName("");
		actions(w, e -> run.run(), label);
		place(w, x, y, width, BAR_H - 2);
		text(label, x, y, width, BAR_H - 2, WHITE, FontID.PLAIN_11).setXTextAlignment(WidgetTextAlignment.CENTER);
	}

	/** Right-click options; a null one is left out. The listener gets its place, from 1. */
	private static void actions(Widget w, Consumer<Integer> run, String... actions)
	{
		w.clearActions();
		for (int i = 0; i < actions.length; i++)
		{
			if (actions[i] != null)
			{
				w.setAction(i + 1, actions[i]);
			}
		}
		w.setHasListener(true);
		w.setOnOpListener((JavaScriptCallback) e -> run.accept(e.getOp() - 1));
	}

	private Widget text(String s, int x, int y, int width, int height, int color, int font)
	{
		Widget w = next(texts, usedTexts++, WidgetType.TEXT);
		w.setText(s);
		w.setTextColor(color);
		w.setFontId(font);
		w.setTextShadowed(true);
		w.setXTextAlignment(WidgetTextAlignment.LEFT);
		w.setYTextAlignment(WidgetTextAlignment.CENTER);
		place(w, x, y, width, height);
		return w;
	}

	/** A widget from the pool. Lines and boxes share one, so whatever made it clickable is cleared. */
	private Widget next(List<Widget> pool, int index, int type)
	{
		if (index >= pool.size())
		{
			pool.add(parent.createChild(-1, type));
		}
		Widget w = pool.get(index);
		w.setHidden(false);
		if (type == WidgetType.RECTANGLE)
		{
			w.clearActions();
			w.setNoClickThrough(false);
			w.setClickMask(w.getClickMask() & ~WidgetConfig.DRAG_ON);
		}
		return w;
	}

	private void hideDrawn()
	{
		rects.forEach(w -> w.setHidden(true));
		texts.forEach(w -> w.setHidden(true));
		icons.forEach(w -> w.setHidden(true));
		boxes.clear();
		usedRects = 0;
		usedTexts = 0;
		usedIcons = 0;
		drawn = null;
	}

	// ---------------------------------------------------------------- setting up

	private void onBox(String link, int action)
	{
		switch (action)
		{
			case 1:
				if (link.equals(view))
				{
					close();
				}
				else
				{
					lastBox = link;
					open(link);
				}
				break;
			case 2:
				importInto(link, true, true);
				break;
			case 3:
				importInto(link, true, false);
				break;
			case 4:
				importInto(link, false, true);
				break;
			case 5:
				itemSearch.tooltipText("Add to " + LoadoutLinks.describe(link)).onItemSelected(id -> addItem(link, id)).build();
				break;
			case 6:
				chatbox.openTextMenuInput("Take every item out of " + LoadoutLinks.describe(link) + "?")
					.option("Yes, clear it", () -> edit(link, l -> l.getItems().clear()))
					.option("No", () -> { })
					.build();
				break;
			default:
				break;
		}
	}

	private void edit(String link, Consumer<Loadout> change)
	{
		if (host.loadouts() != null)
		{
			change.accept(host.loadouts().makeBox(link));
			host.changed();
		}
	}

	private void addItem(String link, int item)
	{
		int normal = itemManager.canonicalize(item);
		String name = itemManager.getItemComposition(normal).getName();
		edit(link, l ->
		{
			if (l.find(normal) == null)
			{
				l.put(normal, name, 1);
			}
		});
	}

	/** Adds what the player carries or wears, laid out like {@link GearLayout}, with the amounts. */
	private void importInto(String link, boolean inventory, boolean gear)
	{
		Map<Integer, Integer> all = inventory ? count(InventoryID.INV) : new LinkedHashMap<>();
		if (gear)
		{
			count(InventoryID.WORN).forEach((item, n) -> all.merge(item, n, Integer::sum));
		}
		if (all.isEmpty())
		{
			host.chat(inventory ? "You have nothing with you to add." : "You're not wearing anything to add.");
			return;
		}
		int[] worn = gear ? slots(InventoryID.WORN) : null;
		GearLayout layout = new GearLayout(worn, gear ? quiver(worn) : 0, inventory ? slots(InventoryID.INV) : null, pouchRunes());
		edit(link, l -> l.importAt(layout, all, item -> itemManager.getItemComposition(item).getName()));
		int added = new HashSet<>(layout.items.values()).size();
		host.chat("Added " + added + (added == 1 ? " item" : " items") + " to " + LoadoutLinks.describe(link) + ".");
	}

	/** The item in each slot of a container by normal id, 0 = empty. */
	private int[] slots(int container)
	{
		ItemContainer c = client.getItemContainer(container);
		return c == null ? new int[0] : Arrays.stream(c.getItems())
			.mapToInt(i -> i.getId() > 0 && i.getQuantity() > 0 ? itemManager.canonicalize(i.getId()) : 0).toArray();
	}

	/** The ammo inside a worn Dizana's quiver, or 0. */
	private int quiver(int[] worn)
	{
		int cape = worn.length > 1 ? worn[1] : 0;
		return cape > 0 && itemManager.getItemComposition(cape).getName().toLowerCase(java.util.Locale.ROOT).contains("dizana")
			&& client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT) > 0
			? Math.max(0, client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO)) : 0;
	}

	/** The runes in the rune pouch the player carries. */
	private List<Integer> pouchRunes()
	{
		List<Integer> out = new ArrayList<>();
		if (Arrays.stream(slots(InventoryID.INV)).noneMatch(POUCHES::contains))
		{
			return out;
		}
		EnumComposition runes = client.getEnum(EnumID.RUNEPOUCH_RUNE);
		for (int i = 0; i < POUCH_TYPES.length; i++)
		{
			int type = client.getVarbitValue(POUCH_TYPES[i]);
			if (type > 0 && client.getVarbitValue(POUCH_AMOUNTS[i]) > 0)
			{
				out.add(runes.getIntValue(type));
			}
		}
		return out;
	}

	/**
	 * Keeps the game and Bank Tags from acting on an item dropped on a box, or dropped anywhere in our view, so
	 * the real bank never changes. What the drop means is worked out in {@link #followDrag()}.
	 */
	public void onDrag()
	{
		Widget item = client.getDraggedWidget();
		if (!started || item == null)
		{
			return;
		}
		boolean bank = item.getId() == InterfaceID.Bankmain.ITEMS;
		if (!bank && item.getId() != InterfaceID.Bankside.ITEMS)
		{
			return;
		}
		dragSeen = true;
		Widget on = client.getDraggedOnWidget();
		if ((bank && view != null) || (on != null && on.getId() == InterfaceID.Bankmain.UNIVERSE && boxes.containsKey(on.getIndex())))
		{
			client.setDraggedOnWidget(null);
		}
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (client.getMouseCurrentButton() == 0 && dragItem > 0 && items != null && parent != null && host.loadouts() != null)
		{
			letGo(items);
		}
	}

	/** Notes the item being dragged, and once it's let go, adds or moves it by where the mouse is. */
	private void followDrag(Widget items)
	{
		Widget w = client.getDraggedWidget();
		boolean bank = w != null && w.getId() == InterfaceID.Bankmain.ITEMS;
		if (w != null)
		{
			if (dragItem < 0 && w.getItemId() > 0 && (bank || w.getId() == InterfaceID.Bankside.ITEMS))
			{
				dragItem = w.getItemId();
				dragBank = bank;
				dragFrom = w.getIndex();
				dragSeen = false;
			}
			return;
		}
		if (dragItem > 0)
		{
			letGo(items);
		}
	}

	private void letGo(Widget items)
	{
		int item = dragItem;
		dragItem = -1;
		net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		String link = boxAt(mouse.getX(), mouse.getY());
		net.runelite.api.Point at = items.getCanvasLocation();
		int spot = at == null ? -1 : spotAt(mouse.getX() - at.getX(), mouse.getY() - at.getY(), items.getHeight(), items.getScrollY());
		log.debug("Random Maxing: let go of {} (bank {}, dragged {}) over box {}, spot {}, view {}", item, dragBank, dragSeen, link, spot, view);
		if (!dragSeen)
		{
			// A click, not a drag.
			return;
		}
		if (link != null)
		{
			if (!dragBank || !link.equals(view))
			{
				addItem(link, item);
			}
			return;
		}
		if (!diceBack.isHidden() && diceBack.getBounds().contains(mouse.getX(), mouse.getY()))
		{
			if (!dragBank || view == null)
			{
				dropOnDice(item);
			}
			return;
		}
		LoadoutItem from = dragBank && view != null && isOpen() ? itemOnView(item, dragFrom) : null;
		if (from != null && spot >= 0)
		{
			boolean insert = client.getVarbitValue(VarbitID.BANK_INSERTMODE) != 0;
			if (content.move(from.getId(), dragFrom, spot, insert))
			{
				showMoved(items);
				host.changed();
			}
		}
	}

	/** Like dropping an item on a tag tab: it goes in the box that's open, or was last, or the current skill's. */
	private void dropOnDice(int item)
	{
		List<Skill> skills = new ArrayList<>(host.mainSkills());
		String link = setup && view != null && !NOW.equals(view) ? view : lastBox != null ? lastBox
			: skills.isEmpty() ? null : LoadoutLinks.skill(skills.get(0));
		if (link == null || host.loadouts() == null)
		{
			host.chat("Right-click the dice, choose Set up and click an icon first, so I know where to add it.");
			return;
		}
		int normal = itemManager.canonicalize(item);
		Loadout box = host.loadouts().box(link);
		boolean had = box != null && box.find(normal) != null;
		addItem(link, item);
		host.chat(itemManager.getItemComposition(normal).getName() + (had ? " is already in " : " added to ") + LoadoutLinks.describe(link) + ".");
	}

	private String boxAt(int x, int y)
	{
		for (Map.Entry<Integer, String> e : boxes.entrySet())
		{
			Widget w = parent.getChild(e.getKey());
			if (w != null && !w.isHidden() && w.getBounds().contains(x, y))
			{
				return e.getValue();
			}
		}
		return null;
	}

	/** The spot at a place in the item area, or -1 outside it. */
	static int spotAt(int x, int y, int height, int scrolled)
	{
		int column = Math.floorDiv(x - ITEMS_X, SPOT_W);
		return y < 0 || y >= height || column < 0 || column >= LoadoutView.PER_ROW ? -1
			: (y + scrolled) / SPOT_H * LoadoutView.PER_ROW + column;
	}

	/** Right-click options on items while a box is open in setup. */
	public void onMenu(MenuEntryAdded e)
	{
		if (!started || !setup || view == null || !"Examine".equals(e.getOption()) || host.loadouts() == null)
		{
			return;
		}
		boolean bank = e.getActionParam1() == InterfaceID.Bankmain.ITEMS;
		Widget w = e.getMenuEntry().getWidget();
		if ((!bank && e.getActionParam1() != InterfaceID.Bankside.ITEMS) || w == null || w.getItemId() <= 0)
		{
			return;
		}
		String link = view;
		String box = LoadoutLinks.describe(link);
		if (!bank)
		{
			int item = w.getItemId();
			option(e, "Add to " + box, () -> addItem(link, item));
			return;
		}
		LoadoutItem i = itemOnView(w.getItemId(), w.getIndex());
		if (i == null)
		{
			return;
		}
		option(e, "Remove from " + box, () -> edit(link, l -> l.removeAt(i.getId(), w.getIndex())));
		option(e, "Duplicate", () -> edit(link, l -> l.duplicate(i.getId(), w.getIndex())));
	}

	private void option(MenuEntryAdded e, String text, Runnable run)
	{
		MenuEntry m = client.getMenu().createMenuEntry(1);
		m.setOption(text).setTarget(e.getTarget()).setType(MenuAction.RUNELITE).onClick(x -> run.run());
	}
}
