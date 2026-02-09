package com.example.app_paint;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.OutputStream;

public class MainActivity extends AppCompatActivity {

    private PaintView paintView;

    private static final int PICK_PDF = 101;

    private PdfRenderer pdfRenderer;
    private PdfRenderer.Page currentPage;
    private ParcelFileDescriptor fileDescriptor;

    private int pageIndex = 0;
    private Bitmap[] annotatedPages;
    private static final int PICK_IMAGE = 202;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        paintView = findViewById(R.id.paintView);
    }

    // ================= TOOLS =================
    public void eraser(View v) { paintView.enableEraser(); }
    public void highlight(View v) { paintView.enableHighlighter(); }
    public void free(View v) { paintView.freeDraw(); }
    public void clearCanvas(View v) { paintView.clearCanvas(); }

    // ================= SHAPES =================
    public void rect(View v) { paintView.rectangle(); }
    public void circle(View v) { paintView.circle(); }
    public void line(View v) { paintView.line(); }
    public void oval(View v) { paintView.oval(); }
    public void triangle(View v) { paintView.triangle(); }

    // ================= SIZE =================
    public void small(View v) { paintView.setBrushSize(6f); }
    public void medium(View v) { paintView.setBrushSize(14f); }
    public void large(View v) { paintView.setBrushSize(26f); }
    public void openImage(View v) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_IMAGE);
    }

    // ================= COLOR PICKER =================
    public void pickColor(View v) {

        int[] colors = {
                Color.BLACK,
                Color.RED,
                Color.BLUE,
                Color.GREEN,
                Color.YELLOW,
                Color.CYAN,
                Color.MAGENTA,
                Color.GRAY
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Choose Color");

        builder.setAdapter(new android.widget.BaseAdapter() {

            @Override
            public int getCount() {
                return colors.length;
            }

            @Override
            public Object getItem(int position) {
                return colors[position];
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                if (convertView == null) {
                    convertView = getLayoutInflater()
                            .inflate(R.layout.item_color, parent, false);
                }

                View colorView = convertView.findViewById(R.id.colorView);
                colorView.setBackgroundColor(colors[position]);

                return convertView;
            }

        }, (dialog, which) -> {
            paintView.setColor(colors[which]);
        });

        builder.show();
    }

    // ================= OPEN PDF =================
    public void openPdf(View v) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("application/pdf");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_PDF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null) return;

        // 🔹 IMAGE PICK
        if (requestCode == PICK_IMAGE) {
            try {
                Bitmap bitmap = MediaStore.Images.Media.getBitmap(
                        this.getContentResolver(),
                        data.getData()
                );
                paintView.addImage(bitmap);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // 🔹 PDF PICK
        if (requestCode == PICK_PDF) {
            openPdfFromUri(data.getData());
        }
    }


    private void openPdfFromUri(Uri uri) {
        try {
            fileDescriptor = getContentResolver().openFileDescriptor(uri, "r");
            pdfRenderer = new PdfRenderer(fileDescriptor);

            int pageCount = pdfRenderer.getPageCount();
            annotatedPages = new Bitmap[pageCount];
            pageIndex = 0;

            // 🔥 IMPORTANT FIX — wait until view is ready
            paintView.post(() -> showPage(0));

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to open PDF", Toast.LENGTH_LONG).show();
        }
    }


    // ================= SHOW PAGE =================
    private void showPage(int index) {

        if (pdfRenderer == null) return;

        // 🔥 If view not ready yet, wait
        if (paintView.getWidth() == 0 || paintView.getHeight() == 0) {
            paintView.post(() -> showPage(index));
            return;
        }

        // Save current page
        if (currentPage != null && pageIndex >= 0 && pageIndex < annotatedPages.length) {
            annotatedPages[pageIndex] = paintView.getFinalBitmap();
            currentPage.close();
            currentPage = null;
        }

        pageIndex = index;
        if (pageIndex < 0 || pageIndex >= pdfRenderer.getPageCount()) return;

        // If already annotated, reuse it
        if (annotatedPages[pageIndex] != null) {
            paintView.setPdfBitmap(annotatedPages[pageIndex]);
            return;
        }

        currentPage = pdfRenderer.openPage(pageIndex);

        int viewWidth = paintView.getWidth();
        int viewHeight = paintView.getHeight();

        Bitmap bitmap = Bitmap.createBitmap(
                viewWidth,
                viewHeight,
                Bitmap.Config.ARGB_8888
        );

        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);

        float scale = Math.min(
                (float) viewWidth / currentPage.getWidth(),
                (float) viewHeight / currentPage.getHeight()
        );

        float dx = (viewWidth - currentPage.getWidth() * scale) / 2;
        float dy = (viewHeight - currentPage.getHeight() * scale) / 2;

        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);
        matrix.postTranslate(dx, dy);

        currentPage.render(bitmap, null, matrix,
                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);

        paintView.setPdfBitmap(bitmap);
    }

    // ================= NAVIGATION =================
    public void nextPage(View v) {
        if (pdfRenderer != null && pageIndex < pdfRenderer.getPageCount() - 1) {
            showPage(pageIndex + 1);
        } else {
            Toast.makeText(this, "Last page reached", Toast.LENGTH_SHORT).show();
        }
    }

    public void prevPage(View v) {
        if (pdfRenderer != null && pageIndex > 0) {
            showPage(pageIndex - 1);
        } else {
            Toast.makeText(this, "First page reached", Toast.LENGTH_SHORT).show();
        }
    }

    // ================= SAVE PDF =================
    public void savePdf(View v) {
        try {
            // Save current page
            if (currentPage != null && pageIndex >= 0 && pageIndex < annotatedPages.length) {
                annotatedPages[pageIndex] = paintView.getFinalBitmap();
            }

            String fileName = "Annotated_" + System.currentTimeMillis() + ".pdf";

            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/PaintApp");

            Uri uri = getContentResolver()
                    .insert(MediaStore.Files.getContentUri("external"), values);

            OutputStream out = getContentResolver().openOutputStream(uri);

            PdfDocument pdfDocument = new PdfDocument();

            for (int i = 0; i < annotatedPages.length; i++) {
                if (annotatedPages[i] == null) continue;

                Bitmap bmp = annotatedPages[i];

                PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                        bmp.getWidth(),
                        bmp.getHeight(),
                        i + 1
                ).create();

                PdfDocument.Page page = pdfDocument.startPage(info);
                page.getCanvas().drawBitmap(bmp, 0, 0, null);
                pdfDocument.finishPage(page);
            }

            pdfDocument.writeTo(out);
            pdfDocument.close();
            out.close();

            Toast.makeText(this, "PDF saved successfully", Toast.LENGTH_LONG).show();

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "PDF save failed", Toast.LENGTH_LONG).show();
        }
    }

    // ================= SAVE IMAGE =================
    public void saveDrawing(View v) {
        try {
            Bitmap bitmap = paintView.getFinalBitmap();
            if (bitmap == null) {
                Toast.makeText(this, "Nothing to save!", Toast.LENGTH_LONG).show();
                return;
            }

            Bitmap finalBitmap = Bitmap.createBitmap(
                    bitmap.getWidth(),
                    bitmap.getHeight(),
                    Bitmap.Config.ARGB_8888
            );

            Canvas canvas = new Canvas(finalBitmap);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(bitmap, 0, 0, null);

            String fileName = "Paint_" + System.currentTimeMillis() + ".png";

            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PaintApp");

            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);

            if (uri == null) {
                Toast.makeText(this, "Failed to create file", Toast.LENGTH_LONG).show();
                return;
            }

            OutputStream out = getContentResolver().openOutputStream(uri);
            if (out == null) {
                Toast.makeText(this, "Failed to open output stream", Toast.LENGTH_LONG).show();
                return;
            }

            finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.flush();
            out.close();

            Toast.makeText(this, "Image saved successfully!", Toast.LENGTH_LONG).show();

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Image save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (currentPage != null) currentPage.close();
            if (pdfRenderer != null) pdfRenderer.close();
            if (fileDescriptor != null) fileDescriptor.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    // ================= SIZE PICKER =================
    public void pickSize(View v) {

        float[] sizes = {6f, 14f, 26f};

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Choose Size");

        builder.setAdapter(new android.widget.BaseAdapter() {

            @Override
            public int getCount() {
                return sizes.length;
            }

            @Override
            public Object getItem(int position) {
                return sizes[position];
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                if (convertView == null) {
                    convertView = getLayoutInflater()
                            .inflate(R.layout.item_size, parent, false);
                }

                View preview = convertView.findViewById(R.id.sizePreview);

                // Change thickness visually
                android.view.ViewGroup.LayoutParams params = preview.getLayoutParams();
                params.height = (int) sizes[position];
                preview.setLayoutParams(params);

                return convertView;
            }

        }, (dialog, which) -> {
            paintView.setBrushSize(sizes[which]);
        });

        builder.show();
    }

    // ================= SHAPE PICKER =================
    public void pickShape(View v) {

        int[] shapeIcons = {
                R.drawable.ic_shape_free,
                R.drawable.ic_shape_line,
                R.drawable.ic_shape_rect,
                R.drawable.ic_shape_circle,
                R.drawable.ic_shape_oval,
                R.drawable.ic_shape_triangle
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Choose Shape");

        builder.setAdapter(new android.widget.BaseAdapter() {

            @Override
            public int getCount() {
                return shapeIcons.length;
            }

            @Override
            public Object getItem(int position) {
                return shapeIcons[position];
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                if (convertView == null) {
                    convertView = getLayoutInflater()
                            .inflate(R.layout.item_shape, parent, false);
                }

                ImageView icon = convertView.findViewById(R.id.shapeIcon);
                icon.setImageResource(shapeIcons[position]);

                return convertView;
            }

        }, (dialog, which) -> {

            switch (which) {
                case 0: paintView.freeDraw(); break;
                case 1: paintView.line(); break;
                case 2: paintView.rectangle(); break;
                case 3: paintView.circle(); break;
                case 4: paintView.oval(); break;
                case 5: paintView.triangle(); break;
            }
        });

        builder.show();
    }


}
