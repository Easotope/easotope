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

package org.easotope.client.admin.part.massspec;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;

import org.easotope.client.Messages;
import org.easotope.client.core.GuiConstants;
import org.easotope.client.core.Icons;
import org.easotope.client.core.adaptors.LoggingAdaptor;
import org.easotope.client.core.adaptors.LoggingPaintAdaptor;
import org.easotope.client.core.adaptors.LoggingSelectionAdaptor;
import org.easotope.client.core.part.ChainedPart;
import org.easotope.client.core.part.EditorComposite;
import org.easotope.client.core.widgets.DateTimeLabel;
import org.easotope.client.core.widgets.VButton;
import org.easotope.client.core.widgets.VDateTime;
import org.easotope.client.core.widgets.VDateTimeListener;
import org.easotope.client.core.widgets.VSelectList;
import org.easotope.client.core.widgets.VSelectListListener;
import org.easotope.client.core.widgets.VText;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.shared.admin.ChannelToMZX10;
import org.easotope.shared.analysis.cache.analysis.AnalysisCache;
import org.easotope.shared.analysis.cache.analysis.repanalysislist.AnalysisCacheRepAnalysisListGetListener;
import org.easotope.shared.analysis.cache.analysis.repanalysislist.RepAnalysisList;
import org.easotope.shared.analysis.cache.analysis.repanalysislist.RepAnalysisListItem;
import org.easotope.shared.analysis.cache.corrinterval.CorrIntervalCache;
import org.easotope.shared.analysis.cache.corrinterval.corrinterval.CorrIntervalCacheCorrIntervalGetListener;
import org.easotope.shared.analysis.cache.corrinterval.corrinterval.CorrIntervalCacheCorrIntervalSaveListener;
import org.easotope.shared.analysis.cache.corrinterval.corrintervallist.CorrIntervalList;
import org.easotope.shared.analysis.cache.corrinterval.corrintervallist.CorrIntervalListItem;
import org.easotope.shared.analysis.cache.corrinterval.session.CorrIntervalCacheSessionListGetListener;
import org.easotope.shared.analysis.cache.corrinterval.session.CorrIntervalCacheSessionSaveListener;
import org.easotope.shared.analysis.cache.corrinterval.session.SessionList;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.core.DateFormat;
import org.easotope.shared.core.cache.logininfo.LoginInfoCache;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.PaintEvent;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.List;

public class CorrIntervalComposite extends EditorComposite implements AnalysisCacheRepAnalysisListGetListener, CorrIntervalCacheCorrIntervalGetListener, CorrIntervalCacheCorrIntervalSaveListener, CorrIntervalCacheSessionListGetListener, CorrIntervalCacheSessionSaveListener {
	private final String DATA_ANALYSIS_LIST_GET = "DATA_ANALYSIS_LIST_GET";
	private final String CORR_INTERVAL_GET = "CORR_INTERVAL_GET";
	private final String CORR_INTERVAL_SAVE = "CORR_INTERVAL_SAVE";

	private Label id;
	private VDateTime validFrom;
	private Canvas validFromError;
	private DateTimeLabel validTo;
	private VButton sessionsFromRuns;
	private VDateTime sessionDate;
	private Canvas sessionDateError;
	private Button addSession;
	private Button deleteSession;
	private List sessionList;
	//private VSpinner batchDelimiter;
	private VText channelToMzX10;
	private Canvas channelToMzX10Error;
	private VText description;
	private VSelectList dataAnalysis;
	private Label dataAnalysisTip;

	private HashMap<Integer,String> dataAnalysisIdToName = new HashMap<Integer,String>();
	private CorrIntervalList lastCorrIntervalList = null;
	private HashSet<Long> corrIntervalDates = new HashSet<Long>();

	private SessionList sessions = null;
	private int sessionsMassSpecId = DatabaseConstants.EMPTY_DB_ID;
	private ArrayList<Session> listedSessions = new ArrayList<Session>();
	private boolean sessionChangePending = false;
	private long addedSessionDate;
	private boolean widgetsEnabled = false;

	public CorrIntervalComposite(ChainedPart chainedPart, Composite parent, int style) {
		super(chainedPart, parent, style);

		final Image errorImage = Icons.getError(parent.getDisplay());

		GridLayout gridLayout = new GridLayout();
		gridLayout.numColumns = 2;
		setLayout(gridLayout);

		Label idLabel = new Label(this, SWT.NONE);
		idLabel.setText(Messages.massSpecCorrIntervalComposite_idLabel);

		id = new Label(this, SWT.NONE);

		Label validFromLabel = new Label(this, SWT.NONE);
		validFromLabel.setText(Messages.massSpecCorrIntervalComposite_validFromLabel);

		Composite validFromComposite = new Composite(this, SWT.NONE);

		gridLayout = new GridLayout();
		gridLayout.numColumns = 2;
		gridLayout.marginHeight = 0;
		gridLayout.marginWidth = 0;
		validFromComposite.setLayout(gridLayout);

		validFrom = new VDateTime(validFromComposite, SWT.CHECK);
		validFrom.addSelectionListener(new VDateTimeListener() {
			@Override
			public void widgetSelected() {
				widgetStatusChanged();
				
				if (getCurrentCorrInterval() == null) {
					setDataAnalysisFromCurrentTime();
				}
			}
		});

		validFromError = new Canvas(validFromComposite, SWT.NONE);
		GridData gridData = new GridData();
		gridData.widthHint = errorImage.getImageData().width;
		gridData.heightHint = errorImage.getImageData().height;
		validFromError.setLayoutData(gridData);
		validFromError.setVisible(false);
		validFromError.addPaintListener(new LoggingPaintAdaptor() {
			public void loggingPaintControl(PaintEvent e) {
				e.gc.setAntialias(SWT.ON);
				e.gc.drawImage(errorImage, 0, 0);
			}
		});

		Label validToLabel = new Label(this, SWT.NONE);
		validToLabel.setText(Messages.massSpecCorrIntervalComposite_validToLabel);

		validTo = new DateTimeLabel(this, SWT.NONE);
		validTo.setDefaultText(Messages.massSpecCorrIntervalComposite_newCorrIntervalValidTo);

//		Label batchDelimiterLabel = new Label(this, SWT.NONE);
//		batchDelimiterLabel.setText(Messages.corrIntervalComposite_batchDelimiterLabel);
//
//		batchDelimiter = new VSpinner(this, SWT.BORDER);
//		batchDelimiter.setMinimum(0);
//		batchDelimiter.setTextLimit(3);
//		batchDelimiter.setMaximum(999);

		Label channelToMzX10Label = new Label(this, SWT.NONE);
		channelToMzX10Label.setText(Messages.massSpecCorrIntervalComposite_channelToMzX10Label);

		Composite channelToMzX10Composite = new Composite(this, SWT.NONE);
		gridLayout = new GridLayout();
		gridLayout.numColumns = 2;
		gridLayout.marginHeight = 0;
		gridLayout.marginWidth = 0;
		channelToMzX10Composite.setLayout(gridLayout);

		channelToMzX10 = new VText(channelToMzX10Composite, SWT.BORDER);
		gridData = new GridData();
		gridData.widthHint = GuiConstants.SHORT_TEXT_INPUT_WIDTH;
		channelToMzX10.setLayoutData(gridData);
		channelToMzX10.setTextLimit(DatabaseConstants.MAX_STRING_LENGTH);
		channelToMzX10.addListener(SWT.KeyUp, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				widgetStatusChanged();
			}
		});

		channelToMzX10Error = new Canvas(channelToMzX10Composite, SWT.NONE);
		gridData = new GridData();
		gridData.widthHint = errorImage.getImageData().width;
		gridData.heightHint = errorImage.getImageData().height;
		channelToMzX10Error.setLayoutData(gridData);
		channelToMzX10Error.setVisible(false);
		channelToMzX10Error.addPaintListener(new LoggingPaintAdaptor() {
			public void loggingPaintControl(PaintEvent e) {
				e.gc.setAntialias(SWT.ON);
				e.gc.drawImage(errorImage, 0, 0);
			}
		});

		Label ignore1 = new Label(this, SWT.NONE);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		ignore1.setLayoutData(gridData);

		Label channelToMzX10Tip = new Label(this, SWT.WRAP);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		gridData.horizontalAlignment = SWT.FILL;
		gridData.grabExcessHorizontalSpace = true;
		channelToMzX10Tip.setLayoutData(gridData);
		channelToMzX10Tip.setText(Messages.massSpecCorrIntervalComposite_channelToMzX10Tip);

		Label descriptionLabel = new Label(this, SWT.NONE);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		descriptionLabel.setLayoutData(gridData);
		descriptionLabel.setText(Messages.massSpecCorrIntervalComposite_descriptionLabel);

		description = new VText(this, SWT.BORDER | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL);
		gridData = new GridData();
		gridData.horizontalAlignment = SWT.FILL;
		gridData.grabExcessHorizontalSpace = true;
		gridData.heightHint = GuiConstants.MULTI_LINE_INPUT_HEIGHT;
		description.setLayoutData(gridData);
		description.setTextLimit(DatabaseConstants.MAX_STRING_LENGTH);
		description.addListener(SWT.KeyUp, new LoggingAdaptor() {
			@Override
			public void loggingHandleEvent(Event event) {
				widgetStatusChanged();
			}
		});

		Label dataAnalysisLabel = new Label(this, SWT.NONE);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		dataAnalysisLabel.setLayoutData(gridData);
		dataAnalysisLabel.setText(Messages.massSpecCorrIntervalComposite_dataAnalysisLabel);

		dataAnalysis = new VSelectList(this, SWT.BORDER);
		gridData = new GridData();
		gridData.horizontalAlignment = SWT.FILL;
		gridData.grabExcessHorizontalSpace = true;
		gridData.heightHint = GuiConstants.MULTI_LINE_INPUT_HEIGHT;
		dataAnalysis.setLayoutData(gridData);
		dataAnalysis.setSelectionEnabled(false);
		dataAnalysis.addListener(new VSelectListListener() {
			@Override
			public void checkBoxesChanged() {
				widgetStatusChanged();
			}

			@Override
			public void selectionChanged() {

			}
		});

		Label sessionsFromRunsLabel = new Label(this, SWT.NONE);
		sessionsFromRunsLabel.setText(Messages.massSpecCorrIntervalComposite_sessionsFromRunsLabel);

		sessionsFromRuns = new VButton(this, SWT.CHECK);
		sessionsFromRuns.addListener(SWT.Selection, new LoggingAdaptor() {
			public void loggingHandleEvent(Event event) {
				widgetStatusChanged();
			}
		});

		Label sessionsLabel = new Label(this, SWT.NONE);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		sessionsLabel.setLayoutData(gridData);
		sessionsLabel.setText(Messages.massSpecCorrIntervalComposite_sessionsLabel);

		Composite sessionsComposite = new Composite(this, SWT.NONE);
		gridData = new GridData();
		gridData.horizontalAlignment = SWT.FILL;
		gridData.grabExcessHorizontalSpace = true;
		sessionsComposite.setLayoutData(gridData);
		gridLayout = new GridLayout();
		gridLayout.marginHeight = 0;
		gridLayout.marginWidth = 0;
		sessionsComposite.setLayout(gridLayout);

		Composite sessionControlsComposite = new Composite(sessionsComposite, SWT.NONE);
		gridLayout = new GridLayout();
		gridLayout.numColumns = 3;
		gridLayout.marginHeight = 0;
		gridLayout.marginWidth = 0;
		gridLayout.horizontalSpacing = 0;
		sessionControlsComposite.setLayout(gridLayout);

		sessionDate = new VDateTime(sessionControlsComposite, SWT.NONE);
		sessionDate.addSelectionListener(new VDateTimeListener() {
			@Override
			public void widgetSelected() {
				widgetStatusChanged();
			}
		});

		Composite sessionButtonsComposite = new Composite(sessionControlsComposite, SWT.NONE);
		gridData = new GridData();
		gridData.horizontalIndent = 13;
		sessionButtonsComposite.setLayoutData(gridData);
		FillLayout fillLayout = new FillLayout();
		fillLayout.type = SWT.HORIZONTAL;
		sessionButtonsComposite.setLayout(fillLayout);

		addSession = new Button(sessionButtonsComposite, SWT.FLAT);
		addSession.setText(Messages.massSpecCorrIntervalComposite_addSessionButton);
		addSession.addSelectionListener(new LoggingSelectionAdaptor() {
			public void loggingWidgetSelected(SelectionEvent e) {
				sessionChangePending = true;
				addedSessionDate = sessionDate.getDate();
				widgetStatusChanged();
				CorrIntervalCache.getInstance().sessionAdd(getCurrentCorrInterval().getMassSpecId(), addedSessionDate, CorrIntervalComposite.this);
			}
		});

		deleteSession = new Button(sessionButtonsComposite, SWT.FLAT);
		deleteSession.setText(Messages.massSpecCorrIntervalComposite_deleteSessionButton);
		deleteSession.addSelectionListener(new LoggingSelectionAdaptor() {
			public void loggingWidgetSelected(SelectionEvent e) {
				sessionChangePending = true;
				int sessionId = listedSessions.get(sessionList.getSelectionIndex()).getId();
				widgetStatusChanged();
				CorrIntervalCache.getInstance().sessionDelete(sessionId, CorrIntervalComposite.this);
			}
		});

		sessionDateError = new Canvas(sessionControlsComposite, SWT.NONE);
		gridData = new GridData();
		gridData.horizontalIndent = 5;
		gridData.widthHint = errorImage.getImageData().width;
		gridData.heightHint = errorImage.getImageData().height;
		sessionDateError.setLayoutData(gridData);
		sessionDateError.setVisible(false);
		sessionDateError.addPaintListener(new LoggingPaintAdaptor() {
			public void loggingPaintControl(PaintEvent e) {
				e.gc.setAntialias(SWT.ON);
				e.gc.drawImage(errorImage, 0, 0);
			}
		});

		sessionList = new List(sessionsComposite, SWT.BORDER | SWT.V_SCROLL | SWT.SINGLE);
		gridData = new GridData();
		gridData.horizontalAlignment = SWT.FILL;
		gridData.grabExcessHorizontalSpace = true;
		gridData.heightHint = GuiConstants.MULTI_LINE_INPUT_HEIGHT;
		sessionList.setLayoutData(gridData);
		sessionList.addSelectionListener(new LoggingSelectionAdaptor() {
			public void loggingWidgetSelected(SelectionEvent e) {
				widgetStatusChanged();
			}
		});

		Label ignore2 = new Label(this, SWT.NONE);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		ignore2.setLayoutData(gridData);

		dataAnalysisTip = new Label(this, SWT.WRAP);
		gridData = new GridData();
		gridData.verticalAlignment = SWT.TOP;
		gridData.horizontalAlignment = SWT.FILL;
		gridData.grabExcessHorizontalSpace = true;
		dataAnalysisTip.setLayoutData(gridData);
		dataAnalysisTip.setText(Messages.massSpecCorrIntervalComposite_dataAnalysisTip);

		int commandId = AnalysisCache.getInstance().repAnalysisListGet(this);
		waitingFor(DATA_ANALYSIS_LIST_GET, commandId);

		AnalysisCache.getInstance().addListener(this);
		CorrIntervalCache.getInstance().addListener(this);
	}

	@Override
	protected void handleDispose() {
		AnalysisCache.getInstance().removeListener(this);
		CorrIntervalCache.getInstance().removeListener(this);
		super.handleDispose();
	}

	private CorrIntervalV2 getCurrentCorrInterval() {
		return (CorrIntervalV2) getCurrentObject();
	}

	private void setDataAnalysisFromCurrentTime() {
		CorrIntervalListItem precedingCorrIntervalListItem = getPrecedingCorrIntervalListItem();
		ArrayList<Integer> checkboxSelection = new ArrayList<Integer>();
		sessionsFromRuns.setSelection(false);

		if (precedingCorrIntervalListItem != null) {
//			batchDelimiter.setSelection(precedingCorrIntervalListItem.getBatchDelimiter());
			channelToMzX10.setText(new ChannelToMZX10(precedingCorrIntervalListItem.getChannelToMZX10()).toString());
			sessionsFromRuns.setSelection(precedingCorrIntervalListItem.isSessionsFromRuns());

			for (int i : precedingCorrIntervalListItem.getSelectedDataAnalysis()) {
				checkboxSelection.add(i);
			}
		}

		dataAnalysis.setCheckboxSelection(checkboxSelection);
	}

	private CorrIntervalListItem getPrecedingCorrIntervalListItem() {
		long date = validFrom.getDate();

		CorrIntervalListItem precedingCorrIntervalListItem = null;

		if (lastCorrIntervalList != null) {
			for (Integer id : lastCorrIntervalList.keySet()) {
				CorrIntervalListItem thisItem = lastCorrIntervalList.get(id);
				long thisDate = thisItem.getDate();

				if (thisDate < date && (precedingCorrIntervalListItem == null || thisDate > precedingCorrIntervalListItem.getDate())) {
					precedingCorrIntervalListItem = thisItem;
				}
			}
		}
		
		return precedingCorrIntervalListItem;
	}

	@Override
	public void setCurrentFieldValues() {
		CorrIntervalV2 currentCorrInterval = getCurrentCorrInterval();

		id.setText(String.valueOf(currentCorrInterval.getId()));
		validFrom.setDate(currentCorrInterval.getValidFrom());

		if (currentCorrInterval.getValidUntil() == DatabaseConstants.MAX_DATE) {
			validTo.unsetDate();
		} else {
			validTo.setDate(currentCorrInterval.getValidUntil());
		}

//		batchDelimiter.setSelection(currentCorrInterval.getBatchDelimiter());
		channelToMzX10.setText(new ChannelToMZX10(currentCorrInterval.getChannelToMzX10()).toString());
		description.setText(currentCorrInterval.getDescription());

		ArrayList<Integer> checkboxSelection = new ArrayList<Integer>();

		for (int id : currentCorrInterval.getDataAnalysis()) {
			checkboxSelection.add(id);
		}

		dataAnalysis.setCheckboxSelection(checkboxSelection);
		dataAnalysisTip.setVisible(false);

		sessionsFromRuns.setSelection(currentCorrInterval.isSessionsFromRuns());
		sessionDate.setDate(currentCorrInterval.getValidUntil() == DatabaseConstants.MAX_DATE ? new Date().getTime() : currentCorrInterval.getValidFrom());
		fillSessionList();
	}

	@Override
	public void setDefaultFieldValues() {
		id.setText(Messages.massSpecCorrIntervalComposite_newRefGasId);
		validFrom.setDate(new Date().getTime());
		validTo.unsetDate();
//		batchDelimiter.setSelection(0);
		channelToMzX10.setText("");
		description.setText("");
		setDataAnalysisFromCurrentTime();
		dataAnalysisTip.setVisible(true);
		sessionDate.setDate(new Date().getTime());
		fillSessionList();
	}

	private void fillSessionList() {
		CorrIntervalV2 currentCorrInterval = getCurrentCorrInterval();
		Integer selectedId = sessionList.getSelectionIndex() == -1 ? null : listedSessions.get(sessionList.getSelectionIndex()).getId();

		listedSessions.clear();
		sessionList.removeAll();

		if (currentCorrInterval == null || sessions == null || sessions.getMassSpecId() != currentCorrInterval.getMassSpecId()) {
			return;
		}

		for (Session session : sessions.values()) {
			if (session.getValidFrom() > currentCorrInterval.getValidFrom() && session.getValidFrom() <= currentCorrInterval.getValidUntil()) {
				listedSessions.add(session);
			}
		}

		Collections.sort(listedSessions, new Comparator<Session>() {
			public int compare(Session session1, Session session2) {
				return Long.compare(session2.getValidFrom(), session1.getValidFrom());
			}
		});

		String timeZoneId = LoginInfoCache.getInstance().getPreferences().getTimeZoneId();
		boolean showTimeZone = LoginInfoCache.getInstance().getPreferences().getShowTimeZone();

		for (Session session : listedSessions) {
			sessionList.add(DateFormat.format(session.getValidFrom(), timeZoneId, showTimeZone, false));

			if (selectedId != null && session.getId() == selectedId) {
				sessionList.select(sessionList.getItemCount() - 1);
			}
		}
	}

	/**
	 * Session changes are sent at once, so they are only allowed while the editor shows exactly
	 * the stored interval. An older interval's date field starts at the interval start, which is
	 * never valid, so its error stays hidden until the date is changed.
	 *
	 * @return true if the error icon was shown or hidden
	 */
	private boolean updateSessionControls() {
		CorrIntervalV2 currentCorrInterval = getCurrentCorrInterval();
		boolean usable = widgetsEnabled && currentCorrInterval != null && !currentCorrInterval.isSessionsFromRuns() && !sessionChangePending && !isDirty() && LoginInfoCache.getInstance().getPermissions().isCanEditCorrIntervals();
		String dateError = null;

		if (usable) {
			long date = sessionDate.getDate();

			if (date <= currentCorrInterval.getValidFrom()) {
				dateError = Messages.massSpecCorrIntervalComposite_sessionTooEarly;

			} else if (date > currentCorrInterval.getValidUntil()) {
				dateError = Messages.massSpecCorrIntervalComposite_sessionTooLate;

			} else {
				for (Session session : listedSessions) {
					if (session.getValidFrom() == date) {
						dateError = Messages.massSpecCorrIntervalComposite_sessionExists;
					}
				}
			}
		}

		sessionDate.setEnabled(usable);
		sessionList.setEnabled(usable);
		addSession.setEnabled(usable && dateError == null);
		deleteSession.setEnabled(usable && sessionList.getSelectionIndex() != -1);

		boolean showError = dateError != null && (sessionDate.hasChanged() || currentCorrInterval.getValidUntil() == DatabaseConstants.MAX_DATE);
		sessionDateError.setToolTipText(dateError);

		if (showError != sessionDateError.getVisible()) {
			sessionDateError.setVisible(showError);
			return true;
		}

		return false;
	}

	@Override
	public void enableWidgets() {
		boolean hasGeneralEditPermission = LoginInfoCache.getInstance().getPermissions().isCanEditCorrIntervals();

		validFrom.setEnabled(hasGeneralEditPermission);
//		batchDelimiter.setEnabled(hasGeneralEditPermission);
		channelToMzX10.setEnabled(hasGeneralEditPermission);
		description.setEnabled(hasGeneralEditPermission);
		dataAnalysis.setCheckboxesEnabled(hasGeneralEditPermission);
		sessionsFromRuns.setEnabled(hasGeneralEditPermission);
		widgetsEnabled = true;
		updateSessionControls();

		if (!hasGeneralEditPermission) {
			validFrom.revert();
//			batchDelimiter.revert();
			channelToMzX10.revert();
			description.revert();
			dataAnalysis.revert();
			sessionsFromRuns.revert();
		}
	}

	@Override
	public void disableWidgets() {
		validFrom.setEnabled(false);
//		batchDelimiter.setEnabled(false);
		channelToMzX10.setEnabled(false);
		description.setEnabled(false);
		dataAnalysis.setCheckboxesEnabled(false);
		sessionsFromRuns.setEnabled(false);
		widgetsEnabled = false;
		updateSessionControls();
	}

	@Override
	public void requestSave(boolean isResend) {
		if (!isResend) {
			raiseInfoBoxes();
		}

		CorrIntervalV2 oldCorrInterval = getCurrentCorrInterval();
		CorrIntervalV2 newCorrInterval = new CorrIntervalV2();

		if (oldCorrInterval != null) {
			newCorrInterval.id = oldCorrInterval.getId();
		}

		newCorrInterval.setSessionsFromRuns(sessionsFromRuns.getSelection());

		CorrIntervalList corrIntervalList = (CorrIntervalList) getSelection().get(MassSpecPart.SELECTION_CORR_INTERVAL_LIST);
		newCorrInterval.setMassSpecId(corrIntervalList.getMassSpecId());
		newCorrInterval.setValidFrom(validFrom.getDate());
		newCorrInterval.setDescription(description.getText());
		newCorrInterval.setBatchDelimiter(0); // batchDelimiter.getSelection());
		newCorrInterval.setChannelToMzX10(new ChannelToMZX10(channelToMzX10.getText()).getMZX10s());

		int[] selection = new int[dataAnalysis.getCheckboxSelection().size()];

		int index = 0;
		for (Integer i : dataAnalysis.getCheckboxSelection()) {
			selection[index] = i;
			index++;
		}

		newCorrInterval.setDataAnalysis(selection);

		int commandId = CorrIntervalCache.getInstance().corrIntervalSave(newCorrInterval, isResend, this);
		waitingFor(CORR_INTERVAL_SAVE, commandId);
	}

	@Override
	protected boolean canDelete() {
		return false;
	}

	@Override
	protected boolean requestDelete() {
		return false;
	}

	private void raiseInfoBoxes() {
		CorrIntervalV2 oldCorrInterval = getCurrentCorrInterval();
		CorrIntervalListItem precedingCorrIntervalListItem = getPrecedingCorrIntervalListItem();

		HashMap<Integer,String> defaultDataAnalysis = new HashMap<Integer,String>();
		HashMap<Integer,String> copyDataAnalysis = new HashMap<Integer,String>();

		for (Integer dataAnalysisId : dataAnalysis.getCheckboxSelection()) {
			if (oldCorrInterval == null || !arrayContainsInt(oldCorrInterval.getDataAnalysis(), dataAnalysisId)) {
				if (precedingCorrIntervalListItem != null && arrayContainsInt(precedingCorrIntervalListItem.getSelectedDataAnalysis(), dataAnalysisId)) {
					copyDataAnalysis.put(dataAnalysisId, dataAnalysisIdToName.get(dataAnalysisId));
				} else {
					defaultDataAnalysis.put(dataAnalysisId, dataAnalysisIdToName.get(dataAnalysisId));
				}
			}
		}

		if (copyDataAnalysis.size() != 0) {
			String plural = copyDataAnalysis.size() == 1 ? "analysis" : "analyses";
			String list = sortedAndFormatDataAnalyses(copyDataAnalysis);
			String timeZoneId = LoginInfoCache.getInstance().getPreferences().getTimeZoneId();
			boolean showTimeZone = LoginInfoCache.getInstance().getPreferences().getShowTimeZone();
			String date = DateFormat.format(precedingCorrIntervalListItem.getDate(), timeZoneId, showTimeZone, false);

			String message = MessageFormat.format(Messages.massSpecCorrIntervalComposite_copyDataAnalyses, plural, list, date);
			getChainedPart().raiseInfo(message);
		}

		if (defaultDataAnalysis.size() != 0) {
			String plural = defaultDataAnalysis.size() == 1 ? "analysis" : "analyses";
			String list = sortedAndFormatDataAnalyses(defaultDataAnalysis);

			String message = MessageFormat.format(Messages.massSpecCorrIntervalComposite_defaultDataAnalyses, plural, list);
			getChainedPart().raiseInfo(message);
		}
	}

	private String sortedAndFormatDataAnalyses(HashMap<Integer,String> copyDataAnalysis) {
		ArrayList<String> sorted = new ArrayList<String>();
		sorted.addAll(copyDataAnalysis.values());
		Collections.sort(sorted);

		String list = "";

		for (String sting : sorted) {
			list += list.isEmpty() ? sting : ", " + sting;
		}

		return list;
	}

	private boolean arrayContainsInt(int[] dataAnalysis, Integer dataAnalysisId) {
		if (dataAnalysisId == null) {
			return false;
		}

		for (int i : dataAnalysis) {
			if (i == dataAnalysisId) {
				return true;
			}
		}

		return false;
	}

	@Override
	protected boolean isDirty() {
		boolean isDirty = false;

		isDirty = isDirty || validFrom.hasChanged();
//		isDirty = isDirty || batchDelimiter.hasChanged();
		isDirty = isDirty || channelToMzX10.hasChanged();
		isDirty = isDirty || description.hasChanged();
		isDirty = isDirty || dataAnalysis.hasChanged();
		isDirty = isDirty || sessionsFromRuns.hasChanged();

		return isDirty;
	}

	@Override
	protected boolean hasError() {
		boolean dateErrorSet = false;
		boolean channelToMzX10ErrorSet = false;

		if (validFrom.hasChanged() && corrIntervalDates.contains(validFrom.getDate())) {
			validFromError.setToolTipText(Messages.massSPecCorrIntervalComposite_validFromDateNotUnique);
			dateErrorSet = true;
		}

		if (dateErrorSet != validFromError.getVisible()) {
			validFromError.setVisible(dateErrorSet);
			layoutNeeded();
		}

		if (channelToMzX10.hasChanged()) {
			ChannelToMZX10 parsed = new ChannelToMZX10(channelToMzX10.getText());

			if (!parsed.isValid()) {
				channelToMzX10Error.setToolTipText(parsed.getErrorMessage());
				channelToMzX10ErrorSet = true;
			}
		}

		if (channelToMzX10ErrorSet != channelToMzX10Error.getVisible()) {
			channelToMzX10Error.setVisible(channelToMzX10ErrorSet);
			layoutNeeded();
		}

		if (updateSessionControls()) {
			layoutNeeded();
		}

		return dateErrorSet || channelToMzX10ErrorSet;
	}

	@Override
	protected boolean selectionHasChanged(HashMap<String,Object> selection) {
		CorrIntervalList currentCorrIntervalList = (CorrIntervalList) selection.get(MassSpecPart.SELECTION_CORR_INTERVAL_LIST);

		if (currentCorrIntervalList != lastCorrIntervalList) {
			lastCorrIntervalList = currentCorrIntervalList;
			corrIntervalDates.clear();

			if (currentCorrIntervalList != null) {
				for (Integer id : currentCorrIntervalList.keySet()) {
					CorrIntervalListItem corrIntervalListItem = currentCorrIntervalList.get(id);
					corrIntervalDates.add(corrIntervalListItem.getDate());
				}

				if (currentCorrIntervalList.getMassSpecId() != sessionsMassSpecId) {
					sessionsMassSpecId = currentCorrIntervalList.getMassSpecId();
					sessions = null;
					CorrIntervalCache.getInstance().sessionListGet(sessionsMassSpecId, this);
				}
			}
		}

		CorrIntervalV2 corrInterval = getCurrentCorrInterval();
		Integer selectedCorrIntervalId = (Integer) selection.get(MassSpecPart.SELECTION_CORR_INTERVAL_ID);

		if (corrInterval == null && selectedCorrIntervalId == null) {
			return false;
		}

		if ((corrInterval == null && selectedCorrIntervalId != null) || (corrInterval != null && selectedCorrIntervalId == null)) {
			return true;
		}

		return corrInterval.getId() != selectedCorrIntervalId;
	}

	@Override
	protected boolean processSelection(HashMap<String,Object> selection) {
		Integer corrIntervalId = (Integer) selection.get(MassSpecPart.SELECTION_CORR_INTERVAL_ID);

		if (corrIntervalId != null) {
			int commandId = CorrIntervalCache.getInstance().corrIntervalGet(corrIntervalId, this);
			waitingFor(CORR_INTERVAL_GET, commandId);
			return true;
		}

		return false;
	}

	private void newDataAnalysisList(RepAnalysisList dataAnalysisList) {
		HashMap<String,Integer> possibilities = new HashMap<String,Integer>();
		dataAnalysisIdToName.clear();

		for (int id : dataAnalysisList.keySet()) {
			RepAnalysisListItem item = dataAnalysisList.get(id);
			possibilities.put(item.getName(), id);
			dataAnalysisIdToName.put(id, item.getName());
		}

		dataAnalysis.setPossibilities(possibilities);
	}

	@Override
	public void repAnalysisListGetCompleted(int commandId, RepAnalysisList dataAnalysisList) {
		newDataAnalysisList(dataAnalysisList);
		doneWaitingFor(DATA_ANALYSIS_LIST_GET);
	}

	@Override
	public void repAnalysisListGetError(int commandId, String message) {
		raiseGetError(DATA_ANALYSIS_LIST_GET, message);
	}

	@Override
	public void corrIntervalGetCompleted(int commandId, CorrIntervalV2 corrInterval) {
		newObject(CORR_INTERVAL_GET, corrInterval);
	}

	@Override
	public void corrIntervalUpdated(int commandId, CorrIntervalV2 corrInterval) {
		updateObject(corrInterval, Messages.massSpec_corrIntervalHasBeenUpdated);
	}

	@Override
	public void corrIntervalGetError(int commandId, String message) {
		raiseGetError(CORR_INTERVAL_GET, message);		
	}

	@Override
	public void corrIntervalSaveCompleted(int commandId, CorrIntervalV2 corrInterval) {
		saveComplete(CORR_INTERVAL_SAVE, corrInterval);
	}

	@Override
	public void corrIntervalSaveError(int commandId, String message) {
		raiseSaveOrDeleteError(CORR_INTERVAL_SAVE, message);
	}

	@Override
	public void corrIntervalRequestResend(int commandId, String message) {
		if (commandIdForKey(CORR_INTERVAL_SAVE) == commandId) {
			raiseResendRequest(CORR_INTERVAL_SAVE, Messages.massSpecCorrIntervalComposite_doYouReallyWantTo + message);
		}
	}

	@Override
	public void sessionListGetCompleted(int commandId, SessionList newSessions) {
		sessionListUpdated(commandId, newSessions);
	}

	@Override
	public void sessionListUpdated(int commandId, SessionList newSessions) {
		if (newSessions.getMassSpecId() == sessionsMassSpecId) {
			sessions = newSessions;
			fillSessionList();
			widgetStatusChanged();
		}
	}

	@Override
	public void sessionListGetError(int commandId, String message) {
		getChainedPart().raiseError(message);
	}

	@Override
	public void sessionAddCompleted(int commandId) {
		sessionChangePending = false;
		CorrIntervalV2 currentCorrInterval = getCurrentCorrInterval();

		if (currentCorrInterval != null) {
			sessionDate.setDate(currentCorrInterval.getValidUntil() == DatabaseConstants.MAX_DATE ? Math.max(new Date().getTime(), addedSessionDate + 60000) : currentCorrInterval.getValidFrom());
		}

		widgetStatusChanged();
	}

	@Override
	public void sessionAddError(int commandId, String message) {
		sessionChangeFailed(message);
	}

	@Override
	public void sessionDeleteCompleted(int commandId) {
		sessionChangePending = false;
		widgetStatusChanged();
	}

	@Override
	public void sessionDeleteError(int commandId, String message) {
		sessionChangeFailed(message);
	}

	private void sessionChangeFailed(String message) {
		sessionChangePending = false;
		getChainedPart().raiseError(message);
		widgetStatusChanged();
	}
}
