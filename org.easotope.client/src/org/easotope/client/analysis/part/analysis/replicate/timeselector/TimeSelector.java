/*
 * Copyright © 2016-2026 by Devon Bowen.
 *
 * This file is part of Easotope.
 *
 * Easotope is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Additional permission under GNU GPL version 3 section 7:
 * If you modify this Program, or any covered work, by linking or combining
 * it with the Eclipse Rich Client Platform (or a modified version of that
 * library), containing parts covered by the terms of the Eclipse Public
 * License, the licensors of this Program grant you additional permission
 * to convey the resulting work. Corresponding Source for a non-source form
 * of such a combination shall include the source code for the parts of the
 * Eclipse Rich Client Platform used as well as that of the covered work.
 *
 * Easotope is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Easotope. If not, see <http://www.gnu.org/licenses/>.
 */

package org.easotope.client.analysis.part.analysis.replicate.timeselector;

import java.util.Arrays;
import java.util.HashMap;

import org.easotope.client.Messages;
import org.easotope.client.analysis.part.analysis.replicate.ReplicateAnalysisPart;
import org.easotope.client.core.ColorCache;
import org.easotope.client.core.GuiConstants;
import org.easotope.client.core.PointDesign;
import org.easotope.client.core.PointStyle;
import org.easotope.client.core.adaptors.LoggingAdaptor;
import org.easotope.client.core.adaptors.LoggingControlAdaptor;
import org.easotope.client.core.adaptors.LoggingGestureAdaptor;
import org.easotope.client.core.adaptors.LoggingMouseAdaptor;
import org.easotope.client.core.adaptors.LoggingMouseMoveAdaptor;
import org.easotope.client.core.adaptors.LoggingMouseTrackAdaptor;
import org.easotope.client.core.adaptors.LoggingPaintAdaptor;
import org.easotope.client.core.adaptors.LoggingSelectionAdaptor;
import org.easotope.client.core.part.ChainedComposite;
import org.easotope.client.core.part.ChainedPart;
import org.easotope.client.core.widgets.SortedCombo;
import org.easotope.framework.commands.Command;
import org.easotope.framework.core.logging.Log;
import org.easotope.framework.core.logging.Log.Level;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.tables.User;
import org.easotope.shared.admin.cache.massspec.MassSpecCache;
import org.easotope.shared.admin.cache.massspec.massspeclist.MassSpecCacheMassSpecListGetListener;
import org.easotope.shared.admin.cache.massspec.massspeclist.MassSpecList;
import org.easotope.shared.admin.cache.standard.StandardCache;
import org.easotope.shared.admin.cache.standard.standard.StandardCacheStandardGetListener;
import org.easotope.shared.admin.cache.user.UserCache;
import org.easotope.shared.admin.cache.user.userlist.UserCacheUserListGetListener;
import org.easotope.shared.admin.cache.user.userlist.UserList;
import org.easotope.shared.admin.tables.Standard;
import org.easotope.shared.analysis.cache.corrinterval.CorrIntervalCache;
import org.easotope.shared.analysis.cache.corrinterval.session.CorrIntervalCacheSessionSaveListener;
import org.easotope.shared.analysis.cache.timeline.TimelineBucket;
import org.easotope.shared.analysis.cache.timeline.TimelineBuckets;
import org.easotope.shared.analysis.cache.timeline.TimelineCache;
import org.easotope.shared.analysis.cache.timeline.TimelineCorrInterval;
import org.easotope.shared.analysis.cache.timeline.TimelineReplicate;
import org.easotope.shared.analysis.cache.timeline.TimelineScan;
import org.easotope.shared.analysis.cache.timeline.TimelineSession;
import org.easotope.shared.analysis.cache.timeline.bounds.TimelineBounds;
import org.easotope.shared.analysis.cache.timeline.bounds.TimelineCacheBoundsGetListener;
import org.easotope.shared.analysis.cache.timeline.bucket.TimelineCacheBucketsGetListener;
import org.easotope.shared.analysis.cache.timeline.bucket.TimelineDelivery;
import org.easotope.shared.core.DateFormat;
import org.easotope.shared.core.cache.logininfo.LoginInfoCache;
import org.easotope.shared.core.cache.logininfo.logininfo.LoginInfoCacheLoginInfoGetListener;
import org.easotope.shared.core.tables.Permissions;
import org.easotope.shared.core.tables.Preferences;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.ControlEvent;
import org.eclipse.swt.events.GestureEvent;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.PaintEvent;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.Pattern;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.layout.FormAttachment;
import org.eclipse.swt.layout.FormData;
import org.eclipse.swt.layout.FormLayout;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Slider;

/**
 * Loads only the buckets around the view from TimelineCache, as the user pans and zooms.
 */
public class TimeSelector extends ChainedComposite implements LoginInfoCacheLoginInfoGetListener, UserCacheUserListGetListener, MassSpecCacheMassSpecListGetListener, StandardCacheStandardGetListener, TimelineCacheBucketsGetListener, TimelineCacheBoundsGetListener, CorrIntervalCacheSessionSaveListener {
	private final double DEFAULT_BUTTON_MAGNIFICATION = 1.1d;
	private final int LOAD_DELAY_MS = 150;
	private final int MINUTES_PER_DAY = 24 * 60;
	private final int CLICK_MAX_DRAG_PIXELS = 3;
	private final int ITEM_MARGIN_PIXELS = 10;
	private final int HATCH_TILE_SIZE = 8;
	private final int HATCH_LINE_RGB = 0x999999;
	private final int TRACKPAD_MOMENTUM_GAP_MS = 200;
	// Far enough from the pointer that choosing the item takes a deliberate move.
	private final int MENU_OFFSET_PIXELS = 8;

	private HashMap<Integer,PointDesign> pointDesignCache = new HashMap<Integer,PointDesign>();
	private HashMap<Integer,PointDesign> fadedPointDesignCache = new HashMap<Integer,PointDesign>();
	private PointDesign scanPointDesign = null;
	private PointDesign fadedScanPointDesign = null;

	private int waitingForMassSpecList = Command.UNDEFINED_ID;
	private int waitingForBounds = Command.UNDEFINED_ID;
	private int waitingForInitialLoad = Command.UNDEFINED_ID;

	private CoordinateTransform coordinateTransform;
	private FindObject findObject;
	private Hover hover;
	private RenderableItems renderableItems;
	private Selection selection;
	private YAxisTypes yAxisTypes;

	private BucketLoader bucketLoader = null;
	private TimelineBounds bounds = null;
	private TimelineDelivery initialLoad = null;
	private boolean sendingBatches = false;
	private Runnable loadRunnable;

	private Integer dragStartX = null;
	private int dragLastX;
	private boolean dragged = false;

	private boolean trackpadGestureBegun = false;
	private boolean trackpadScrolling = false;
	private long lastTrackpadScrollTime;

	private boolean alreadyDrawing = false;

	private SortedCombo massSpec;
	private Label selectionLabel;
	private FormAttachment selectionLabelFormAttachment;
	private Button magnifyButton;
	private Button reduceButton;
	private Canvas canvas;
	private Image imageCache;
	private Slider slider;
	private Image hatchTile;
	private Pattern hatchPattern;

	public TimeSelector(ChainedPart chainedPart, Composite parent, int style) {
		super(chainedPart, parent, style);

		FormLayout formLayout = new FormLayout();
		formLayout.marginTop = GuiConstants.FORM_LAYOUT_MARGIN;
		formLayout.marginLeft = GuiConstants.FORM_LAYOUT_MARGIN;
		formLayout.marginRight = GuiConstants.FORM_LAYOUT_MARGIN;
		formLayout.marginBottom = GuiConstants.FORM_LAYOUT_MARGIN;
		setLayout(formLayout);

		coordinateTransform = new CoordinateTransform();
		renderableItems = new RenderableItems();
		yAxisTypes = new YAxisTypes();
		findObject = new FindObject(coordinateTransform, renderableItems, yAxisTypes);
		hover = new Hover(coordinateTransform, yAxisTypes, findObject);
		selection = new Selection(coordinateTransform, renderableItems, yAxisTypes);

		pointDesignCache.put(DatabaseConstants.EMPTY_DB_ID, new PointDesign(getDisplay(), ColorCache.getColor(getDisplay(), ColorCache.BLACK), PointStyle.X));
		fadedPointDesignCache.put(DatabaseConstants.EMPTY_DB_ID, new PointDesign(getDisplay(), ColorCache.getFadedColor(getDisplay(), ColorCache.BLACK), PointStyle.X));
		scanPointDesign = new PointDesign(getDisplay(), ColorCache.getColor(getDisplay(), ColorCache.BLACK), PointStyle.S);
		fadedScanPointDesign = new PointDesign(getDisplay(), ColorCache.getFadedColor(getDisplay(), ColorCache.BLACK), PointStyle.S);

		// a transparent tile, so the stripes also show over the selected interval's band
		ImageData hatchTileData = new ImageData(HATCH_TILE_SIZE, HATCH_TILE_SIZE, 24, new PaletteData(0xFF0000, 0x00FF00, 0x0000FF));
		hatchTileData.alphaData = new byte[HATCH_TILE_SIZE * HATCH_TILE_SIZE];

		for (int i=0; i<HATCH_TILE_SIZE; i++) {
			hatchTileData.setPixel(i, HATCH_TILE_SIZE - 1 - i, HATCH_LINE_RGB);
			hatchTileData.setAlpha(i, HATCH_TILE_SIZE - 1 - i, 255);
		}

		// Pattern needs GDI+ on Windows; on failure drawUnloadedRegions falls back to a plain fill.
		try {
			hatchTile = new Image(getDisplay(), hatchTileData);
			hatchPattern = new Pattern(getDisplay(), hatchTile);
		} catch (RuntimeException e) {
			Log.getInstance().log(Level.INFO, this, "could not create hatch pattern, using plain fill", e);
		}

		loadRunnable = new Runnable() {
			@Override
			public void run() {
				try {
					loadBucketsForView();
				} catch (RuntimeException e) {
					Log.getInstance().log(Level.INFO, TimeSelector.this, "unexpected exception", e);
				}
			}
		};

		Composite massSpecComposite = new Composite(this, SWT.NONE);
		FormData formData = new FormData();
		formData.top = new FormAttachment(0);
		formData.left = new FormAttachment(0);
		massSpecComposite.setLayoutData(formData);
		GridLayout gridLayout = new GridLayout();
		gridLayout.numColumns = 2;
		gridLayout.marginWidth = 0;
		massSpecComposite.setLayout(gridLayout);

		Label massSpecLabel = new Label(massSpecComposite, SWT.NONE);
		GridData gridData = new GridData();
		gridData.verticalAlignment = SWT.CENTER;
		massSpecLabel.setLayoutData(gridData);
		massSpecLabel.setText(Messages.correctionPart_massSpecLabel);

		massSpec = new SortedCombo(massSpecComposite, SWT.READ_ONLY);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.CENTER;
		gridData.widthHint = GuiConstants.SHORT_COMBO_INPUT_WIDTH;
		massSpec.setLayoutData(gridData);
		massSpec.addListener(SWT.Selection, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				setMassSpec(massSpec.getSelectedInteger());
			}
		});

		Composite labelComposite = new Composite(this, SWT.NONE);
		formData = new FormData();
		formData.top = new FormAttachment(0);
		formData.left = selectionLabelFormAttachment = new FormAttachment(50, 0);
		formData.bottom = new FormAttachment(massSpecComposite, 0, SWT.BOTTOM);
		labelComposite.setLayoutData(formData);
		gridLayout = new GridLayout();
		gridLayout.numColumns = 1;
		gridLayout.marginWidth = 0;
		labelComposite.setLayout(gridLayout);
		
		selectionLabel = new Label(labelComposite, SWT.NONE);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.CENTER;
		gridData.grabExcessVerticalSpace = true;
		selectionLabel.setLayoutData(gridData);

		Composite buttonComposite = new Composite(this, SWT.NONE);
		formData = new FormData();
		formData.top = new FormAttachment(0);
		formData.right = new FormAttachment(100);
		buttonComposite.setLayoutData(formData);
		FillLayout fillLayout = new FillLayout();
		fillLayout.type = SWT.HORIZONTAL;
		buttonComposite.setLayout(fillLayout);

		magnifyButton = new Button(buttonComposite, SWT.FLAT);
		magnifyButton.setText(Messages.timeSelector_magnify);
		magnifyButton.addListener(SWT.Selection, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				magnify(canvas.getSize().x / 2, DEFAULT_BUTTON_MAGNIFICATION);
			}
		});

		reduceButton = new Button(buttonComposite, SWT.FLAT);
		reduceButton.setText(Messages.timeSelector_shrink);
		reduceButton.addListener(SWT.Selection, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				magnify(canvas.getSize().x / 2, 1.0d / DEFAULT_BUTTON_MAGNIFICATION);
			}
		});

		Composite displayComposite = new Composite(this, SWT.BORDER);
		formData = new FormData();
		formData.top = new FormAttachment(massSpecComposite);
		formData.left = new FormAttachment(0);
		formData.right = new FormAttachment(100);
		formData.bottom = new FormAttachment(100);
		displayComposite.setLayoutData(formData);
		displayComposite.setLayout(new FormLayout());

		slider = new Slider(displayComposite, SWT.HORIZONTAL);
		formData = new FormData();
		formData.left = new FormAttachment(0);
		formData.right = new FormAttachment(100);
		formData.bottom = new FormAttachment(100);
		slider.setLayoutData(formData);
		slider.addListener(SWT.Selection, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				if (coordinateTransform.isReady()) {
					coordinateTransform.updateVisibleDataRange(slider.getSelection(), slider.getSelection() + slider.getThumb());
					viewChanged();
				}
			}
		});

		canvas = new Canvas(displayComposite, SWT.NO_BACKGROUND);
		formData = new FormData();
		formData.top = new FormAttachment(0);
		formData.left = new FormAttachment(0);
		formData.right = new FormAttachment(100);
		formData.bottom = new FormAttachment(slider);
		canvas.setLayoutData(formData);
		canvas.addControlListener(new LoggingControlAdaptor() {
			public void loggingControlResized(ControlEvent e) {
				if (coordinateTransform.isReady()) {
					coordinateTransform.updateCanvasSizeX(canvas.getSize().x);
					viewChanged();
				}
			}
		});
		canvas.addPaintListener(new LoggingPaintAdaptor() {
			public void loggingPaintControl(PaintEvent e) {
				TimeSelector.this.paintControl(e);
			}
		});
		canvas.addGestureListener(new LoggingGestureAdaptor() {
			@Override
			public void loggingGesture(GestureEvent e) {
				if (!coordinateTransform.isReady()) {
					return;
				}

				if (e.detail == SWT.GESTURE_BEGIN) {
					trackpadGestureBegun = true;
					coordinateTransform.gestureBegin(e.x);
					hover.reset();
					clearAndRedraw();

				} else if (e.detail == SWT.GESTURE_MAGNIFY) {
					coordinateTransform.gestureMagnify(e.magnification);
					viewChanged();

				} else if (e.detail == SWT.GESTURE_PAN) {
					// On macOS every scroll, trackpad or mouse wheel, comes first as GESTURE_PAN, and
					// doit=false stops SWT turning it into a wheel event. A trackpad scroll arrives inside
					// a begun gesture, followed by momentum events with no gesture phase; these are
					// recognised by arriving less than TRACKPAD_MOMENTUM_GAP_MS apart. Not tested on
					// other platforms.
					long time = e.time & 0xFFFFFFFFL;

					if (trackpadGestureBegun || (trackpadScrolling && time - lastTrackpadScrollTime < TRACKPAD_MOMENTUM_GAP_MS)) {
						trackpadScrolling = true;
						lastTrackpadScrollTime = time;
						e.doit = false;
					} else {
						trackpadScrolling = false;
					}

				} else if (e.detail == SWT.GESTURE_END) {
					trackpadGestureBegun = false;
					coordinateTransform.gestureEnd();
					viewChanged();
				}
			}
		});
		canvas.addListener(SWT.MouseVerticalWheel, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				magnify(event.x, (event.count > 0) ? DEFAULT_BUTTON_MAGNIFICATION : 1.0d / DEFAULT_BUTTON_MAGNIFICATION);
			}
		});
		canvas.addMouseMoveListener(new LoggingMouseMoveAdaptor() {
			public void loggingMouseMove(MouseEvent e) {
				if (dragStartX != null && coordinateTransform.isReady()) {
					if (Math.abs(e.x - dragStartX) > CLICK_MAX_DRAG_PIXELS) {
						dragged = true;
					}

					if (dragged) {
						coordinateTransform.pan(e.x - dragLastX);
						dragLastX = e.x;
						viewChanged();
						return;
					}
				}

				hover.reset();
				clearAndRedraw();
			}
		});
		canvas.addMouseTrackListener(new LoggingMouseTrackAdaptor() {
			public void loggingMouseEnter(MouseEvent e) {
				hover.reset();
				clearAndRedraw();
			}

			public void loggingMouseExit(MouseEvent e) {
				// a gesture's GESTURE_END may not reach the canvas once the pointer has left it
				boolean gestureWasOpen = trackpadGestureBegun;
				trackpadGestureBegun = false;
				trackpadScrolling = false;

				if (gestureWasOpen && coordinateTransform.isReady()) {
					coordinateTransform.gestureEnd();
					viewChanged();
					return;
				}

				hover.reset();
				clearAndRedraw();
			}

			public void loggingMouseHover(MouseEvent e) {
				if (coordinateTransform.isReady() && dragStartX == null) {
					locateObject(e.x, e.y);
					hover.setHoverObject();
					clearAndRedraw();
				}
			}
		});
		canvas.addMouseListener(new LoggingMouseAdaptor() {
			@Override
			public void loggingMouseDoubleClick(MouseEvent e) {

			}

			@Override
			public void loggingMouseDown(MouseEvent e) {
				if (e.button == 1) {
					dragStartX = e.x;
					dragLastX = e.x;
					dragged = false;
				}
			}

			@Override
			public void loggingMouseUp(MouseEvent e) {
				if (e.button == 1 && dragStartX != null) {
					if (!dragged) {
						mouseClick(e);
					}

					dragStartX = null;
					dragged = false;
				}
			}
		});

		canvas.addListener(SWT.MenuDetect, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				raiseSessionMenu(event);
			}
		});

		UserCache.getInstance().userListGet(this);
		waitingForMassSpecList = MassSpecCache.getInstance().massSpecListGet(this);
		getChainedPart().setCursor();

		UserCache.getInstance().addListener(this);
		MassSpecCache.getInstance().addListener(this);
		TimelineCache.getInstance().addListener(this);
	}

	@Override
	protected void handleDispose() {
		getDisplay().timerExec(-1, loadRunnable);

		UserCache.getInstance().removeListener(this);
		MassSpecCache.getInstance().removeListener(this);
		TimelineCache.getInstance().removeListener(this);

		if (hatchPattern != null) {
			hatchPattern.dispose();
		}

		if (hatchTile != null) {
			hatchTile.dispose();
		}

		if (imageCache != null) {
			imageCache.dispose();
		}
	}

	private void magnify(int aroundX, double magnification) {
		if (!coordinateTransform.isReady()) {
			return;
		}

		coordinateTransform.gestureBegin(aroundX);
		coordinateTransform.gestureMagnify(magnification);
		coordinateTransform.gestureEnd();

		viewChanged();
	}

	private void viewChanged() {
		hover.reset();
		setSlider();
		scheduleLoad();
		clearAndRedraw();
	}

	/**
	 * Finds nothing where the bucket under the mouse isn't loaded yet.
	 */
	private void locateObject(int mouseX, int mouseY) {
		long date = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(mouseX));

		if (bucketLoader != null && bucketLoader.isHeld(TimelineBuckets.index(date))) {
			findObject.setLocation(mouseX, mouseY);
		} else {
			findObject.clear();
		}
	}

	private void mouseClick(MouseEvent e) {
		if (!coordinateTransform.isReady()) {
			return;
		}

		locateObject(e.x, e.y);
		selection.setSelection(findObject.getReplicate());
		publishSelection();
		clearAndRedraw();
	}

	/**
	 * Offers exactly one item: deleting the session nearest the pointer, or else adding one at the
	 * pointer's time. Nothing is offered near an interval marker.
	 */
	private void raiseSessionMenu(Event event) {
		if (event.detail != SWT.MENU_MOUSE || !coordinateTransform.isReady() || dragStartX != null || !LoginInfoCache.getInstance().getPermissions().isCanEditCorrIntervals()) {
			return;
		}

		Point point = canvas.toControl(event.x, event.y);
		long date = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(point.x));

		if (bucketLoader == null || !bucketLoader.isHeld(TimelineBuckets.index(date))) {
			return;
		}

		findObject.setLocation(point.x, point.y);

		if (findObject.getCorrInterval() != null) {
			return;
		}

		final TimelineSession session = findObject.getSession();
		final int massSpecId = massSpec.getSelectedInteger();
		TimelineCorrInterval corrInterval = renderableItems.getCorrIntervalForDate(session != null ? session.getValidFrom() : date);

		final Menu menu = new Menu(canvas.getShell(), SWT.POP_UP);
		MenuItem menuItem = new MenuItem(menu, SWT.PUSH);
		menuItem.setText(session != null ? Messages.timeSelector_deleteSession : Messages.timeSelector_addSession);
		menuItem.setEnabled(corrInterval != null && !corrInterval.isSessionsFromRuns());
		menuItem.addSelectionListener(new LoggingSelectionAdaptor() {
			@Override
			public void loggingWidgetSelected(SelectionEvent e) {
				if (session != null) {
					CorrIntervalCache.getInstance().sessionDelete(session.getId(), TimeSelector.this);
				} else {
					CorrIntervalCache.getInstance().sessionAdd(massSpecId, date, TimeSelector.this);
				}
			}
		});
		// Disposed later because on some platforms the selection arrives after the menu hides.
		menu.addListener(SWT.Hide, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event e) {
				getDisplay().asyncExec(() -> menu.dispose());
			}
		});

		menu.setLocation(event.x + MENU_OFFSET_PIXELS, event.y + MENU_OFFSET_PIXELS);
		menu.setVisible(true);
	}

	private void publishSelection() {
		TimelineReplicate replicate = selection.getReplicate();
		TimelineCorrInterval corrInterval = selection.getCorrInterval();

		HashMap<String,Object> hashmap = new HashMap<String,Object>();
		hashmap.put(ReplicateAnalysisPart.SELECTION_CORR_INTERVAL_ID, (corrInterval != null) ? corrInterval.getId() : null);
		hashmap.put(ReplicateAnalysisPart.SELECTION_REPLICATE_ID, (replicate != null) ? replicate.getId() : null);
		hashmap.put(ReplicateAnalysisPart.SELECTION_REPLICATE_IS_A_STANDARD, replicate != null && replicate.getStandardId() != DatabaseConstants.EMPTY_DB_ID);
		propogateSelection(hashmap);

		if (replicate == null) {
			setSelectionLabel("");

		} else {
			String newLabel = "";

			for (String string : hover.getDisplayInfo(replicate, null, corrInterval, null)) {
				newLabel += newLabel.isEmpty() ? string : "    " + string; 
			}

			setSelectionLabel(newLabel);
		}
	}

	private void setSelectionLabel(String label) {
		selectionLabel.setText(label);
		selectionLabel.pack();
		selectionLabelFormAttachment.offset = -(selectionLabel.getSize().x / 2);
		layout();
	}

	private void setSlider() {
		if (!coordinateTransform.isReady()) {
			slider.setValues(0, 0, 99, 100, 0, 0);
			slider.setEnabled(false);
			return;
		}

		int timeInMinutesAtFirstPixel = coordinateTransform.pixelXToTimeInMinutes(CoordinateTransform.EDGE_PIXELS);
		int timeInMinutesAtLastPixel = coordinateTransform.pixelXToTimeInMinutes(canvas.getSize().x - 1 - CoordinateTransform.EDGE_PIXELS);

		int visibleRange = timeInMinutesAtLastPixel - timeInMinutesAtFirstPixel + 1;

		slider.setValues(timeInMinutesAtFirstPixel, coordinateTransform.getStartTimeInMinutes(), coordinateTransform.getEndTimeInMinutes(), visibleRange, Math.max(1, (int) (visibleRange / 100.0d)), visibleRange);
		slider.setEnabled(true);
	}

	private void clearAndRedraw() {
		if (alreadyDrawing) {
			return;
		}

		if (imageCache != null) {
			imageCache.dispose();
			imageCache = null;
		}

		canvas.redraw();
	}

	private void scheduleLoad() {
		getDisplay().timerExec(-1, loadRunnable);
		getDisplay().timerExec(LOAD_DELAY_MS, loadRunnable);
	}

	private void loadBucketsForView() {
		if (isDisposed() || bucketLoader == null || bounds == null || !coordinateTransform.isReady()) {
			return;
		}

		long viewStartDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(0));
		long viewEndDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(canvas.getSize().x - 1));

		bucketLoader.planView(viewStartDate, viewEndDate, bounds.getFirstDateForMassSpec(), bounds.getLastDateForMassSpec());
		sendBatches();
	}

	/**
	 * A batch the cache already holds is delivered during timelineBucketsGet, which calls back into
	 * timelineBucketsGetCompleted; sendingBatches stops that callback sending more batches itself.
	 */
	private void sendBatches() {
		sendingBatches = true;

		try {
			BucketLoader.Batch batch;

			while ((batch = bucketLoader.nextBatch()) != null) {
				int commandId = TimelineCache.getInstance().timelineBucketsGet(bucketLoader.getMassSpecId(), batch.getIndexes(), this);
				bucketLoader.batchSent(batch, commandId);
			}

		} finally {
			sendingBatches = false;
		}
	}

	private void bucketsChanged() {
		renderableItems.setBuckets(bucketLoader.getHeldBuckets());

		if (selection.refresh()) {
			publishSelection();
		}

		hover.reset();
		clearAndRedraw();
	}

	/**
	 * Called whenever the bounds or the initial load arrive or change. Sets up the view the first
	 * time both are present.
	 */
	private void boundsOrInitialLoadChanged() {
		if (bounds == null || initialLoad == null) {
			return;
		}

		if (bounds.getFirstDateForMassSpec() == DatabaseConstants.EMPTY_DATE) {
			coordinateTransform.reset();
			magnifyButton.setEnabled(false);
			reduceButton.setEnabled(false);
			setSlider();
			clearAndRedraw();
			return;
		}

		int[] dataRange = dataRangeInMinutes();

		if (coordinateTransform.isReady()) {
			coordinateTransform.setDataRange(dataRange[0], dataRange[1]);

		} else {
			long viewStartDate = initialLoad.getInitialStartDate();
			long viewEndDate = initialLoad.getInitialEndDate();

			if (viewStartDate == DatabaseConstants.EMPTY_DATE) {
				viewStartDate = bounds.getFirstDateForMassSpec();
				viewEndDate = bounds.getLastDateForMassSpec();
			}

			int viewStart = dateToTimeInMinutes(viewStartDate);
			int viewEnd = dateToTimeInMinutes(viewEndDate);

			if (viewStart == viewEnd) {
				viewStart -= MINUTES_PER_DAY;
				viewEnd += MINUTES_PER_DAY;
			}

			coordinateTransform.initTransform(canvas.getSize().x, Math.min(dataRange[0], viewStart), Math.max(dataRange[1], viewEnd), viewStart, viewEnd);
			magnifyButton.setEnabled(true);
			reduceButton.setEnabled(true);
		}

		viewChanged();
	}

	/**
	 * Data spanning less than a minute gets a day on each side, so there is something to zoom.
	 */
	private int[] dataRangeInMinutes() {
		int start = dateToTimeInMinutes(bounds.getFirstDateForMassSpec());
		int end = dateToTimeInMinutes(bounds.getLastDateForMassSpec());

		if (start == end) {
			start -= MINUTES_PER_DAY;
			end += MINUTES_PER_DAY;
		}

		return new int[] { start, end };
	}

	private void paintControl(PaintEvent e) {
		if (imageCache == null) {
			alreadyDrawing = true;

			imageCache = new Image(getDisplay(), canvas.getSize().x, canvas.getSize().y);
			GC gc = new GC(imageCache);

			Font font = new Font(getDisplay(), "Arial", 12, SWT.NORMAL);
			gc.setFont(font);
			gc.setAntialias(SWT.ON);
			gc.setTextAntialias(SWT.ON);

			yAxisTypes.setImageParams(gc, canvas.getSize().y);

			if (coordinateTransform.isReady()) {
				selection.renderSelection(gc, canvas.getSize().x);
				drawUnloadedRegions(gc);

				int textOffset = 2;
				String timeZone = LoginInfoCache.getInstance().getPreferences().getTimeZoneId();
				boolean showTimeZone = LoginInfoCache.getInstance().getPreferences().getShowTimeZone();
				gc.setForeground(ColorCache.getColor(getDisplay(), ColorCache.BLACK));
				gc.setBackground(ColorCache.getColor(getDisplay(), ColorCache.WHITE));

				long leftDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(0));
				String timestamp = DateFormat.format(leftDate, timeZone, showTimeZone, false);
				Point textExtent = gc.textExtent(timestamp);
				int textX = textOffset;
				int textY = canvas.getSize().y - textExtent.y - textOffset;
				gc.drawText(timestamp, textX, textY);

				long rightDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(canvas.getSize().x - 1));
				timestamp = DateFormat.format(rightDate, timeZone, showTimeZone, false);
				textExtent = gc.textExtent(timestamp);
				textX = canvas.getSize().x - textExtent.x - textOffset;
				gc.drawText(timestamp, textX, textY);

				long middleDate = rightDate / 2 + leftDate / 2 + (rightDate % 2 == 1 && leftDate % 2 == 1 ? 1 : 0);
				timestamp = DateFormat.format(middleDate, timeZone, showTimeZone, false);
				textExtent = gc.textExtent(timestamp);
				textX = canvas.getSize().x / 2 - textExtent.x / 2;
				gc.drawText(timestamp, textX, textY);

				DateAndObject[] sortedRenderableItems = renderableItems.getSortedRenderableItems();
				long firstVisibleDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(-ITEM_MARGIN_PIXELS));
				int lastVisibleTimeInMinutes = coordinateTransform.pixelXToTimeInMinutes(canvas.getSize().x + ITEM_MARGIN_PIXELS);
				int index = Arrays.binarySearch(sortedRenderableItems, new DateAndObject(firstVisibleDate, null));

				if (index < 0) {
					index = -index - 1;

				} else {
					// binarySearch may land anywhere in a run of equal minutes
					while (index > 0 && sortedRenderableItems[index - 1].getTimeInMinutes() == sortedRenderableItems[index].getTimeInMinutes()) {
						index--;
					}
				}

				for (; index < sortedRenderableItems.length && sortedRenderableItems[index].getTimeInMinutes() <= lastVisibleTimeInMinutes; index++) {
					// an interval comes with every bucket it overlaps, so its start can lie in a bucket still loading
					if (!bucketLoader.isHeld(TimelineBuckets.index(timeInMinutesToDate(sortedRenderableItems[index].getTimeInMinutes())))) {
						continue;
					}

					Object item = sortedRenderableItems[index].getObject();
					int x = coordinateTransform.timeInMinutesToPixelX(sortedRenderableItems[index].getTimeInMinutes());

					if (item instanceof TimelineCorrInterval) {
						gc.setBackground(ColorCache.getColor(getDisplay(), ColorCache.BLACK));
						gc.fillPolygon(new int[] { x, yAxisTypes.getCorrIntervalTopY(), x+4, yAxisTypes.getCorrIntervalBaseY(), x-4, yAxisTypes.getCorrIntervalBaseY() });

					} else if (item instanceof TimelineSession) {
						gc.setForeground(ColorCache.getColor(getDisplay(), ColorCache.BLACK));
						gc.setLineWidth(3);
						gc.setLineStyle(SWT.LINE_DOT);
						gc.drawLine(x, yAxisTypes.getCorrIntervalTopY(), x, yAxisTypes.getCorrIntervalBaseY());
						gc.setLineStyle(SWT.LINE_SOLID);
						gc.setLineWidth(1);

					} else if (item instanceof TimelineReplicate) {
						TimelineReplicate replicate = (TimelineReplicate) item;

						if (!pointDesignCache.containsKey(replicate.getStandardId())) {
							pointDesignCache.put(replicate.getStandardId(), null);
							StandardCache.getInstance().standardGet(replicate.getStandardId(), this);
						}

						PointDesign pointDesign = (replicate.isDisabled() ? fadedPointDesignCache : pointDesignCache).get(replicate.getStandardId());

						if (pointDesign != null) {
							if (replicate.getStandardId() == DatabaseConstants.EMPTY_DB_ID) {
								pointDesign.draw(gc, x, yAxisTypes.getSamplesY(), false);
							} else {
								pointDesign.draw(gc, x, yAxisTypes.getStandardsY(), false);
							}
						}

					} else if (item instanceof TimelineScan) {
						gc.setBackground(ColorCache.getColor(getDisplay(), ColorCache.BLACK));
						(((TimelineScan) item).isDisabled() ? fadedScanPointDesign : scanPointDesign).draw(gc, x, yAxisTypes.getScansY(), false);
					}
				}
			}

			hover.drawHoverInfo(gc, canvas.getSize().x);

			font.dispose();
			gc.dispose();

			alreadyDrawing = false;
		}

		e.gc.drawImage(imageCache, 0, 0);
	}

	/**
	 * Only the part of each bucket that lies within the mass spec's data is hatched.
	 */
	private void drawUnloadedRegions(GC gc) {
		if (bucketLoader == null || bounds == null || bounds.getFirstDateForMassSpec() == DatabaseConstants.EMPTY_DATE) {
			return;
		}

		int canvasSizeX = canvas.getSize().x;
		long viewStartDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(0));
		long viewEndDate = timeInMinutesToDate(coordinateTransform.pixelXToTimeInMinutes(canvasSizeX - 1));
		long firstIndex = TimelineBuckets.index(Math.max(viewStartDate, bounds.getFirstDateForMassSpec()));
		long lastIndex = TimelineBuckets.index(Math.min(viewEndDate, bounds.getLastDateForMassSpec()));

		if (hatchPattern != null) {
			gc.setBackgroundPattern(hatchPattern);
		} else {
			gc.setBackground(ColorCache.getColor(getDisplay(), ColorCache.GREY));
		}

		for (long index = firstIndex; index <= lastIndex; index++) {
			if (bucketLoader.isHeld(index)) {
				continue;
			}

			long startDate = Math.max(TimelineBuckets.start(index), bounds.getFirstDateForMassSpec());
			long endDate = Math.min(TimelineBuckets.end(index), bounds.getLastDateForMassSpec());
			int startX = Math.max(-1, coordinateTransform.timeInMinutesToPixelX(dateToTimeInMinutes(startDate)));
			int endX = Math.min(canvasSizeX, coordinateTransform.timeInMinutesToPixelX(dateToTimeInMinutes(endDate)));

			gc.fillRectangle(startX, 0, Math.max(1, endX - startX), yAxisTypes.getCorrIntervalBaseY());
		}

		if (hatchPattern != null) {
			gc.setBackgroundPattern(null);
		}
	}

	private long timeInMinutesToDate(int timeInMinutes) {
		return ((long) timeInMinutes) * 1000 * 60;
	}

	private int dateToTimeInMinutes(long date) {
		return (int) (date / 1000 / 60);
	}

	private void setMassSpecList(MassSpecList massSpecList) {
		massSpec.setPossibilities(massSpecList);

		if (massSpec.getSelectedInteger() == -1) {
			massSpec.selectFirst();
			setMassSpec(massSpec.getSelectedInteger());
		}
	}

	private void setMassSpec(int massSpecId) {
		if (massSpecId == -1) {
			return;
		}

		getDisplay().timerExec(-1, loadRunnable);

		coordinateTransform.reset();
		renderableItems.reset();
		hover.reset();
		selection.reset();
		publishSelection();

		bucketLoader = new BucketLoader(massSpecId);
		bounds = null;
		initialLoad = null;

		waitingForBounds = TimelineCache.getInstance().timelineBoundsGet(massSpecId, this);
		waitingForInitialLoad = TimelineCache.getInstance().timelineInitialLoad(massSpecId, this);

		getChainedPart().setCursor();
		setSlider();
		clearAndRedraw();
	}

	@Override
	public void timelineBucketsGetCompleted(int commandId, TimelineDelivery delivery) {
		if (bucketLoader == null || delivery.getMassSpecId() != bucketLoader.getMassSpecId()) {
			return;
		}

		bucketLoader.delivered(commandId, delivery);

		if (waitingForInitialLoad != Command.UNDEFINED_ID && commandId == waitingForInitialLoad) {
			waitingForInitialLoad = Command.UNDEFINED_ID;
			initialLoad = delivery;
			getChainedPart().setCursor();
			boundsOrInitialLoadChanged();
		}

		bucketsChanged();

		if (!sendingBatches) {
			sendBatches();
		}
	}

	@Override
	public void timelineBucketsGetError(int commandId, String message) {
		if (waitingForInitialLoad != Command.UNDEFINED_ID && commandId == waitingForInitialLoad) {
			waitingForInitialLoad = Command.UNDEFINED_ID;
			getChainedPart().setCursor();
			getEasotopePart().raiseError(message);
			return;
		}

		if (bucketLoader != null && bucketLoader.failed(commandId)) {
			Log.getInstance().log(Level.INFO, this, "timeline buckets could not be loaded: " + message);

			if (!sendingBatches) {
				sendBatches();
			}
		}
	}

	@Override
	public void timelineBucketUpdated(int commandId, TimelineBucket bucket) {
		if (bucketLoader == null || bucket.getMassSpecId() != bucketLoader.getMassSpecId()) {
			return;
		}

		if (bucketLoader.updated(bucket)) {
			bucketsChanged();
		}
	}

	@Override
	public void timelineBoundsGetCompleted(int commandId, TimelineBounds bounds) {
		if (bucketLoader == null || bounds.getMassSpecId() != bucketLoader.getMassSpecId()) {
			return;
		}

		waitingForBounds = Command.UNDEFINED_ID;
		this.bounds = bounds;
		getChainedPart().setCursor();
		boundsOrInitialLoadChanged();
	}

	@Override
	public void timelineBoundsGetError(int commandId, String message) {
		if (waitingForBounds != Command.UNDEFINED_ID && commandId == waitingForBounds) {
			waitingForBounds = Command.UNDEFINED_ID;
			getChainedPart().setCursor();
			getEasotopePart().raiseError(message);
		}
	}

	@Override
	public void timelineBoundsUpdated(int commandId, TimelineBounds bounds) {
		if (bucketLoader == null || this.bounds == null || bounds.getMassSpecId() != bucketLoader.getMassSpecId()) {
			return;
		}

		this.bounds = bounds;
		boundsOrInitialLoadChanged();
	}

	@Override
	public void massSpecListGetCompleted(int commandId, MassSpecList massSpecList) {
		if (commandId == Command.UNDEFINED_ID || commandId == waitingForMassSpecList) {
			setMassSpecList(massSpecList);
			waitingForMassSpecList = Command.UNDEFINED_ID;
			getChainedPart().setCursor();
		}
	}

	@Override
	public void massSpecListUpdated(int commandId, MassSpecList massSpecList) {
		if (waitingForMassSpecList == Command.UNDEFINED_ID) {
			setMassSpecList(massSpecList);
		}
	}

	@Override
	public void massSpecListGetError(int commandId, String message) {
		if (commandId == Command.UNDEFINED_ID || commandId == waitingForMassSpecList) {
			getEasotopePart().raiseError(message);
			waitingForMassSpecList = Command.UNDEFINED_ID;
			getChainedPart().setCursor();
		}
	}

	@Override
	public void standardGetCompleted(int commandId, final Standard standard) {
		setStandard(standard);
	}

	@Override
	public void standardUpdated(int commandId, final Standard standard) {
		setStandard(standard);
	}

	private void setStandard(Standard standard) {
		PointStyle pointStyle = PointStyle.values()[standard.getShapeId()];
		pointDesignCache.put(standard.getId(), new PointDesign(getDisplay(), standard.getColorId(), pointStyle));
		fadedPointDesignCache.put(standard.getId(), new PointDesign(getDisplay(), ColorCache.getFadedColorFromPalette(getDisplay(), standard.getColorId()), pointStyle));
		hover.setStandardName(standard.getId(), standard.getName());
		clearAndRedraw();
	}

	@Override
	public void standardGetError(int commandId, String message) {
		getEasotopePart().raiseError(message);
	}

	@Override
	public void userListGetCompleted(int commandId, UserList userList) {
		hover.setUserList(userList);
	}

	@Override
	public void userListUpdated(int commandId, UserList userList) {
		hover.setUserList(userList);
	}

	@Override
	public void userListGetError(int commandId, String message) {
		getEasotopePart().raiseError(message);
	}

	@Override
	public boolean stillCallabled() {
		return !isDisposed();
	}

	/**
	 * Background bucket loads don't count, so the cursor doesn't flicker while panning.
	 */
	@Override
	public boolean isWaiting() {
		return waitingForMassSpecList != Command.UNDEFINED_ID
				|| waitingForBounds != Command.UNDEFINED_ID
				|| waitingForInitialLoad != Command.UNDEFINED_ID;
	}

	@Override
	public void setWidgetsEnabled() {
		massSpec.setEnabled(true);
		magnifyButton.setEnabled(true);
		reduceButton.setEnabled(true);
		canvas.setEnabled(true);
		slider.setEnabled(true);
	}

	@Override
	public void setWidgetsDisabled() {
		massSpec.setEnabled(false);
		magnifyButton.setEnabled(false);
		reduceButton.setEnabled(false);
		canvas.setEnabled(false);
		slider.setEnabled(false);
	}

	@Override
	protected void receiveAddRequest() {
		// ignore
	}

	@Override
	protected void cancelAddRequest() {
		// ignore
	}

	@Override
	protected void receiveSelection() {
		// ignore
	}

	@Override
	public void sessionAddCompleted(int commandId) {
		// the resulting SessionsUpdated event reloads the affected buckets
	}

	@Override
	public void sessionAddError(int commandId, String message) {
		getChainedPart().raiseError(message);
	}

	@Override
	public void sessionDeleteCompleted(int commandId) {
		// the resulting SessionsUpdated event reloads the affected buckets
	}

	@Override
	public void sessionDeleteError(int commandId, String message) {
		getChainedPart().raiseError(message);
	}

	@Override
	public void loginInfoUpdated(int commandId, User user, Permissions permissions, Preferences preferences) {
		//TODO what to do here?
	}
}
