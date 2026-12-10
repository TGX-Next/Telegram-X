/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.thunderdog.challegram.data;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.FormattedText;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSets;
import org.thunderdog.challegram.util.text.TextEntity;
import org.thunderdog.challegram.widget.PageBlockView;

import java.util.ArrayList;

import me.vkryl.core.collection.LongSparseIntArray;
import me.vkryl.core.lambda.Destroyable;
import tgx.td.Td;

public class PageBlockTable extends PageBlock implements Destroyable {
  private static final int MARGIN_BOTTOM = 6;
  private static final int MARGIN_HORIZONTAL = 12;
  private final int cellPadding;

  private final Cell[] cellsList;
  private final int totalColumnsCount;
  private final int totalRowsCount;

  public PageBlockTable (ViewController<?> context, TdApi.PageBlockTable block, int quoteLevel, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    super(context, block, quoteLevel);
    cellPadding = Screen.dp(block.isCompact ? 4f : 8f);

    final LongSparseIntArray keys = new LongSparseIntArray(50);
    final ArrayList<Cell> cellsList = new ArrayList<>();

    int currentIndexY = 0;
    for (TdApi.PageBlockTableCell[] rowCells : block.cells) {
      int currentIndexX = 0;
      for (TdApi.PageBlockTableCell cell : rowCells) {
        while (keys.get(currentIndexX, 0) > 0) {
          currentIndexX += 1;
        }
        cellsList.add(new Cell(this, cell, currentIndexX, currentIndexY, FormattedText.parseRichText(context, cell.text, openParameters)));
        for (int x = 0; x < cell.colspan; x++) {
          long key = currentIndexX + x;
          keys.put(key, Math.max(cell.rowspan, keys.get(key, 0)));
        }
        currentIndexX += cell.colspan;
      }
      currentIndexY += 1;
      for (int a = 0; a < keys.size(); a++) {
        keys.setValueAt(a, Math.max(keys.valueAt(a) - 1, 0));
      }
    }

    int columnsCount = 0;
    int rowsCount = 0;

    for (Cell cell : cellsList) {
      columnsCount = Math.max(columnsCount, cell.cellPositionEndX());
      rowsCount = Math.max(rowsCount, cell.cellPositionEndY());
    }

    this.cellsList = cellsList.toArray(new Cell[0]);
    this.totalColumnsCount = columnsCount;
    this.totalRowsCount = rowsCount;
  }

  @Override
  public int getRelatedViewType () {
    return ListItem.TYPE_PAGE_BLOCK_TABLE;
  }

  @Override
  public void requestIcons (ComplexReceiver receiver) {
    int mediaOffset = 0;
    for (Cell cell : cellsList) {
      if (cell.text != null && cell.text.hasMedia()) {
        int mediaCount = cell.text.getMediaCount();
        cell.text.requestMedia(receiver, mediaOffset, mediaCount);
        mediaOffset += mediaCount;
      }
    }
    receiver.clearReceiversWithHigherKey(mediaOffset);
  }

  private TGMessageRich source;
  private boolean rtl;

  @Override
  protected void bindMessage (TGMessageRich source, boolean rtl) {
    this.source = source;
    this.rtl = rtl;
  }

  private int tableHeight;
  private int customTableWidth;

  @Override
  protected int computeHeight (View view, final int maxContentWidth) {
    final int horizontalMargin = Screen.dp(MARGIN_HORIZONTAL);
    final int topMargin = getContentTop();
    final int bottomMargin = Screen.dp(MARGIN_BOTTOM);
    final int defaultWidth = Math.max(1, maxContentWidth - horizontalMargin * 2);

    for (Cell cell : cellsList) {
      cell.prepareToBuild(defaultWidth);
    }

    final TableLayout tableLayoutMaxWidth = TableLayout.valueOf(this.cellsList, totalColumnsCount, totalRowsCount, Cell.METRIC_TYPE_MAX);
    final TableLayout tableLayoutMinWidth = TableLayout.valueOf(this.cellsList, totalColumnsCount, totalRowsCount, Cell.METRIC_TYPE_MIN);

    final float[] tableCordsX;
    final float[] tableCordsY;
    if (tableLayoutMaxWidth.tableWidth <= defaultWidth) {
      float diff = defaultWidth - tableLayoutMaxWidth.tableWidth;
      float add = diff / totalColumnsCount;

      final float[] columnsWidth = new float[tableLayoutMaxWidth.columnWidth.length];
      for (int a = 0; a < columnsWidth.length; a++) {
        columnsWidth[a] = tableLayoutMaxWidth.columnWidth[a] + add;
      }

      tableCordsX = TableLayout.computeCordsArray(columnsWidth);
      tableCordsY = tableLayoutMaxWidth.cellsY;
    } else if (tableLayoutMinWidth.tableWidth <= defaultWidth) {
      final float W = defaultWidth - tableLayoutMinWidth.tableWidth;
      final float D = tableLayoutMaxWidth.tableWidth - tableLayoutMinWidth.tableWidth;

      final float[] columnsWidth = new float[tableLayoutMaxWidth.columnWidth.length];
      for (int a = 0; a < columnsWidth.length; a++) {
        final float d = tableLayoutMaxWidth.columnWidth[a] -  tableLayoutMinWidth.columnWidth[a];
        columnsWidth[a] = tableLayoutMinWidth.columnWidth[a] + (d * W / D);
      }

      tableCordsX = TableLayout.computeCordsArray(columnsWidth);
      for (Cell cell : cellsList) {
        cell.build((int) Math.ceil(tableCordsX[cell.cellPositionEndX()] - tableCordsX[cell.cellPositionStartX()] + 2));
      }
      tableCordsY = TableLayout.computeCordsArrayY(cellsList, totalRowsCount, Cell.METRIC_TYPE_CURRENT);
    } else {
      tableCordsX = tableLayoutMinWidth.cellsX;
      for (Cell cell : cellsList) {
        cell.build((int) Math.ceil(tableCordsX[cell.cellPositionEndX()] - tableCordsX[cell.cellPositionStartX()] + 2));
      }
      tableCordsY = TableLayout.computeCordsArrayY(cellsList, totalRowsCount, Cell.METRIC_TYPE_CURRENT);
    }

    customTableWidth = Math.round(tableCordsX[tableCordsX.length - 1]);

    for (Cell cell : cellsList) {
      cell.bounds.set(
        Math.round(tableCordsX[cell.cellPositionStartX()]),
        Math.round(tableCordsY[cell.cellPositionStartY()]),
        Math.round(tableCordsX[cell.cellPositionEndX()]),
        Math.round(tableCordsY[cell.cellPositionEndY()]));
      if (rtl) {
        int left = customTableWidth - cell.bounds.right;
        cell.bounds.right = customTableWidth - cell.bounds.left;
        cell.bounds.left = left;
      }
      cell.bounds.offset(horizontalMargin, topMargin);
      if (cell.text != null && cell.text.hasMedia()) {
        cell.text.notifyMediaChanged(null);
      }
    }

    this.tableHeight = Math.round(tableCordsY[tableCordsY.length - 1]);

    return topMargin + tableHeight + bottomMargin;
  }

  @Override
  public int getCustomWidth () {
    return customTableWidth + Screen.dp(MARGIN_HORIZONTAL) * 2;
  }

  private @Nullable Cell findAnchorCell (String anchor) {
    for (Cell cell : cellsList) {
      if (cell.formattedText != null && cell.formattedText.entities != null) {
        for (TextEntity entity : cell.formattedText.entities) {
          if (entity.hasAnchor(anchor)) {
            return cell;
          }
        }
      }
    }
    return null;
  }

  @Override
  public boolean hasChildAnchor (@NonNull String anchor) {
    return findAnchorCell(anchor) != null;
  }

  @Override
  public int getChildAnchorTop (@NonNull String anchor, int viewWidth) {
    if (getMaxWidth() == 0) {
      getHeight(null, viewWidth);
    }
    Cell cell = findAnchorCell(anchor);
    if (cell == null || cell.text == null) {
      return 0;
    }
    return cell.textTop() + cell.text.findAnchorTop(anchor);
  }

  @Override
  public boolean handleTouchEvent (View view, MotionEvent e) {
    for (Cell cell : cellsList) {
      if (cell.text != null && cell.text.onTouchEvent(view, e, source != null ? source : context instanceof Text.ClickCallback ? (Text.ClickCallback) context : null))
        return true;
    }
    return false;
  }

  @Override
  protected int getContentTop () {
    return Screen.dp(Td.isEmpty(((TdApi.PageBlockTable) block).caption) ? 6f : 2f);
  }

  @Override
  protected int getContentHeight () {
    return this.tableHeight;
  }

  @Override
  protected <T extends View & DrawableProvider> void drawInternal (T view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    final TdApi.PageBlockTable table = (TdApi.PageBlockTable) this.block;
    for (Cell cell : cellsList) {
      if (cell.cell.isHeader || (table.isStriped && cell.cellPositionStartY() % 2 == 0)) {
        c.drawRect(cell.bounds, Paints.fillingPaint(Theme.backgroundColor()));
      }
      if (table.isBordered) {
        c.drawRect(cell.bounds, Paints.strokeSeparatorPaint(Theme.separatorColor()));
      }
      if (cell.text != null) {
        int restoreCount = Views.save(c);
        c.clipRect(cell.bounds);
        cell.text.draw(c, cell.bounds.left + cellPadding, cell.bounds.right - cellPadding, 0, cell.textTop(), source != null ? source.getTextColorSet() : null, 1f, iconReceiver);
        Views.restore(c, restoreCount);
      }
    }
  }

  @Override
  public void performDestroy () {
    for (Cell cell : cellsList) {
      cell.performDestroy();
    }
  }

  private static class TableLayout {
    public final float[] columnWidth;
    public final float[] rowHeight;
    public final float[] cellsX;
    public final float[] cellsY;
    public final int tableWidth;
    public final int tableHeight;

    private TableLayout (float[] columnWidth, float[] rowHeight) {
      this.columnWidth = columnWidth;
      this.rowHeight = rowHeight;
      this.cellsX = computeCordsArray(columnWidth);
      this.cellsY = computeCordsArray(rowHeight);
      this.tableWidth = Math.round(cellsX[cellsX.length - 1]);
      this.tableHeight = Math.round(cellsY[cellsY.length - 1]);
    }

    public static float[] computeCordsArray (float[] size) {
      final float[] cords = new float[size.length + 1];
      for (int a = 0; a < size.length; a++) {
        cords[a + 1] = cords[a] + size[a];
      }

      return cords;
    }

    public static float[] computeCordsArrayY (Cell[] cells, int rowsCount, int metricType) {
      float[] rowHeight = new float[rowsCount];

      for (Cell cell : cells) {
        final float height = cell.height(metricType);
        for (int row = cell.cellPositionStartY(); row < cell.cellPositionEndY(); row++) {
          rowHeight[row] = Math.max(rowHeight[row], height / cell.cell.rowspan);
        }
      }

      return computeCordsArray(rowHeight);
    }

    public static TableLayout valueOf (Cell[] cells, int columnsCount, int rowsCount, int metricType) {
      float[] columnWidth = new float[columnsCount];
      float[] rowHeight = new float[rowsCount];

      for (Cell cell : cells) {
        final float width = cell.width(metricType);
        for (int column = cell.cellPositionStartX(); column < cell.cellPositionEndX(); column++) {
          columnWidth[column] = Math.max(columnWidth[column], width / cell.cell.colspan);
        }
        final float height = cell.height(metricType);
        for (int row = cell.cellPositionStartY(); row < cell.cellPositionEndY(); row++) {
          rowHeight[row] = Math.max(rowHeight[row], height / cell.cell.rowspan);
        }
      }

      return new TableLayout(columnWidth, rowHeight);
    }
  }

  private static class Cell implements Destroyable {
    private static final int METRIC_TYPE_MAX = 0;
    private static final int METRIC_TYPE_MIN = 1;
    private static final int METRIC_TYPE_CURRENT = 2;

    private final PageBlockTable parent;
    private final @NonNull TdApi.PageBlockTableCell cell;
    private final int cellPositionX, cellPositionY;

    private int heightForMinimalPossibleWidth;
    private int heightForMaximalPossibleWidth;
    private int minimalPossibleWidth;
    private int maximalPossibleWidth;

    private final @Nullable FormattedText formattedText;
    private @Nullable Text text;

    private final Rect bounds = new Rect();

    private int textTop () {
      switch (cell.valign.getConstructor()) {
        case TdApi.PageBlockVerticalAlignmentTop.CONSTRUCTOR:
          return bounds.top + parent.cellPadding;
        case TdApi.PageBlockVerticalAlignmentMiddle.CONSTRUCTOR:
          return bounds.centerY() - (text.getHeight() - text.getLineSpacing()) / 2;
        case TdApi.PageBlockVerticalAlignmentBottom.CONSTRUCTOR:
          return bounds.bottom - parent.cellPadding - text.getHeight();
        default:
          throw new UnsupportedOperationException(cell.toString());
      }
    }

    public Cell (PageBlockTable parent, @NonNull TdApi.PageBlockTableCell cell, int cellPositionX, int cellPositionY, @Nullable FormattedText formattedText) {
      this.parent = parent;
      this.cell = cell;
      this.cellPositionX = cellPositionX;
      this.cellPositionY = cellPositionY;
      this.formattedText = formattedText;
    }

    public int width (int metricType) {
      if (metricType == METRIC_TYPE_CURRENT) {
        return width();
      }
      return ((metricType == METRIC_TYPE_MIN ? minimalPossibleWidth : maximalPossibleWidth) + parent.cellPadding * 2);
    }

    public int height (int metricType) {
      if (metricType == METRIC_TYPE_CURRENT) {
        return height();
      }
      return (metricType == METRIC_TYPE_MIN ? heightForMinimalPossibleWidth : heightForMaximalPossibleWidth) + parent.cellPadding * 2;
    }

    public int cellPositionStartX () {
      return cellPositionX;
    }

    public int cellPositionEndX () {
      return cellPositionX + cell.colspan;
    }

    public int cellPositionStartY () {
      return cellPositionY;
    }

    public int cellPositionEndY () {
      return cellPositionY + cell.rowspan;
    }

    public int width () {
      return text != null ? text.getWidth() + parent.cellPadding * 2 : 0;
    }

    public int height () {
      return text != null ? text.getHeight() + parent.cellPadding * 2 : 0;
    }

    public void prepareToBuild (int maxCellWidth) {
      if (formattedText != null) {
        if (text != null) {
          text.performDestroy();
        }

        final int maxTextWidth = maxCellWidth - parent.cellPadding * 2;

        Text.Builder b = new Text.Builder(formattedText.text, maxTextWidth, PageBlockRichText.getParagraphProvider(), TextColorSets.InstantView.NORMAL)
          .entities(formattedText.entities, (text, specificMedia) -> {
            for (View view : parent.currentViews) {
              if (view instanceof PageBlockView) {
                if (!text.invalidateMediaContent(((PageBlockView) view).getIconReceiver(), specificMedia)) {
                  ((PageBlockView) view).invalidateIconsContent(parent);
                }
              }
            }
          })
          .textFlags(Text.FLAG_ARTICLE | Text.FLAG_CUSTOM_LONG_PRESS | Text.FLAG_ALWAYS_BREAK)
          .viewProvider(parent.currentViews);
        switch (cell.align.getConstructor()) {
          case TdApi.PageBlockHorizontalAlignmentLeft.CONSTRUCTOR:
            b.addFlags(Text.FLAG_ALIGN_LEFT);
            break;
          case TdApi.PageBlockHorizontalAlignmentCenter.CONSTRUCTOR:
            b.addFlags(Text.FLAG_ALIGN_CENTER);
            break;
          case TdApi.PageBlockHorizontalAlignmentRight.CONSTRUCTOR:
            b.addFlags(Text.FLAG_ALIGN_RIGHT);
            break;
        }
        text = b.build();

        minimalPossibleWidth = text.getWidth();
        heightForMinimalPossibleWidth = text.getHeight();

        text.setTextFlag(Text.FLAG_ALWAYS_BREAK, false);
        text.changeMaxWidth(maxTextWidth, true);

        maximalPossibleWidth = text.getWidth();
        heightForMaximalPossibleWidth = text.getHeight();
      } else {
        text = null;
        minimalPossibleWidth = 0;
        heightForMinimalPossibleWidth = 0;
        maximalPossibleWidth = 0;
        heightForMaximalPossibleWidth = 0;
      }
    }

    public void build (int maxCellWidth) {
      if (text != null) {
        text.changeMaxWidth(maxCellWidth - parent.cellPadding * 2);
      }
    }

    @Override
    public void performDestroy () {
      if (text != null) {
        text.performDestroy();
      }
    }
  }
}
