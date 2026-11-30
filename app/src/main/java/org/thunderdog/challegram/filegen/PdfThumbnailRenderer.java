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
package org.thunderdog.challegram.filegen;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.annotation.Nullable;

import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

import me.vkryl.annotation.MadeByLLM;

@MadeByLLM(value = "sonnet-5.5", id = "pdf-thumbnails")
final class PdfThumbnailRenderer {
  private PdfThumbnailRenderer () {
  }

  @MadeByLLM(value = "gpt-6", id = "pr-1121-android13")
  @Nullable
  static Bitmap render (String originalPath, String conversion, int resolution) throws IOException {
    String path = originalPath;
    if (!conversion.isEmpty()) {
      int separator = conversion.lastIndexOf(',');
      if (!conversion.startsWith("content://") || separator <= "content://".length()) {
        throw new IOException("Invalid PDF source conversion");
      }
      path = conversion.substring(0, separator);
    }
    try (PdfRenderer renderer = openRenderer(path)) {
      if (renderer.getPageCount() == 0) {
        return null;
      }
      try (PdfRenderer.Page page = renderer.openPage(0)) {
        int width = page.getWidth();
        int height = page.getHeight();
        if (width <= 0 || height <= 0) {
          throw new IOException("Invalid PDF page dimensions");
        }

        // A fixed canvas lets TDLib know the dimensions before opening the PDF on the worker.
        float scale = (float) resolution / Math.max(width, height);
        Matrix transform = new Matrix();
        transform.setScale(scale, scale);
        transform.postTranslate(
          (resolution - width * scale) / 2,
          (resolution - height * scale) / 2
        );
        Bitmap bitmap = Bitmap.createBitmap(resolution, resolution, Bitmap.Config.ARGB_8888);
        try {
          bitmap.eraseColor(Color.WHITE);
          page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
          return bitmap;
        } catch (RuntimeException e) {
          bitmap.recycle();
          throw e;
        }
      }
    }
  }

  @MadeByLLM(value = "gpt-6", id = "pr-1121-android13")
  private static PdfRenderer openRenderer (String path) throws IOException {
    ParcelFileDescriptor descriptor = path.startsWith("content://") ?
      AppContext.get().getContentResolver().openFileDescriptor(Uri.parse(path), "r") :
      ParcelFileDescriptor.open(new File(path), ParcelFileDescriptor.MODE_READ_ONLY);
    if (descriptor == null) {
      throw new FileNotFoundException("PDF source unavailable");
    }
    try {
      return new PdfRenderer(descriptor);
    } catch (IOException | RuntimeException e) {
      // PdfRenderer owns the descriptor only after successful construction.
      try {
        descriptor.close();
      } catch (IOException closeError) {
        e.addSuppressed(closeError);
      }
      throw e;
    }
  }
}
