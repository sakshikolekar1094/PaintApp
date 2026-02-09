package com.example.app_paint;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class PaintView extends View {
    // Image layer
    private Bitmap insertedImage;
    private float imageX = 100, imageY = 100;
    private boolean isDraggingImage = false;
    private float offsetX, offsetY;

    private Bitmap baseBitmap, drawBitmap, previewBitmap;
    private Canvas drawCanvas, previewCanvas;
    private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path path = new Path();

    private enum Mode { FREE, RECT, CIRCLE, LINE, OVAL, TRIANGLE }
    private Mode mode = Mode.FREE;

    private enum Tool { PEN, HIGHLIGHT, ERASER }
    private Tool currentTool = Tool.PEN;

    private float startX, startY;
    private int color = Color.BLACK;
    private float stroke = 10f;

    public PaintView(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {

        if (baseBitmap == null) {
            baseBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            new Canvas(baseBitmap).drawColor(Color.WHITE);
        }

        drawBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        previewBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);

        drawCanvas = new Canvas(drawBitmap);
        previewCanvas = new Canvas(previewBitmap);
    }


    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawBitmap(baseBitmap, 0, 0, null);

        if (insertedImage != null) {
            canvas.drawBitmap(insertedImage, imageX, imageY, null);
        }

        canvas.drawBitmap(drawBitmap, 0, 0, null);
        canvas.drawBitmap(previewBitmap, 0, 0, null);
        canvas.drawPath(path, paint);
    }
    public void addImage(Bitmap bitmap) {

        // resize image if too large (max 70% of view)
        float maxWidth = getWidth() * 0.7f;
        float maxHeight = getHeight() * 0.7f;

        float scale = Math.min(
                maxWidth / bitmap.getWidth(),
                maxHeight / bitmap.getHeight()
        );

        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);

        insertedImage = Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.getWidth(),
                bitmap.getHeight(),
                matrix,
                true
        );

        imageX = 100;
        imageY = 100;

        invalidate();
    }


    private void setupPaint() {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);

        switch (currentTool) {
            case ERASER:
                paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                paint.setAlpha(255);
                break;
            case HIGHLIGHT:
                paint.setXfermode(null);
                paint.setColor(color);
                paint.setAlpha(90);
                paint.setStrokeWidth(stroke * 2);
                break;
            case PEN:
            default:
                paint.setXfermode(null);
                paint.setColor(color);
                paint.setAlpha(255);
                paint.setStrokeWidth(stroke);
                break;
        }
    }


    @Override
    public boolean onTouchEvent(MotionEvent e) {

        float x = e.getX();
        float y = e.getY();

        switch (e.getAction()) {

            case MotionEvent.ACTION_DOWN:

                // 🔹 Check if touching inserted image
                if (insertedImage != null) {
                    if (x >= imageX && x <= imageX + insertedImage.getWidth()
                            && y >= imageY && y <= imageY + insertedImage.getHeight()) {

                        isDraggingImage = true;
                        offsetX = x - imageX;
                        offsetY = y - imageY;
                        return true; // stop drawing
                    }
                }

                // 🔹 Normal drawing start
                startX = x;
                startY = y;
                path.reset();
                path.moveTo(x, y);
                setupPaint();
                break;


            case MotionEvent.ACTION_MOVE:

                // 🔹 If dragging image
                if (isDraggingImage) {
                    imageX = x - offsetX;
                    imageY = y - offsetY;
                    invalidate();
                    return true;
                }

                // 🔹 Normal drawing
                if (mode == Mode.FREE) {
                    path.lineTo(x, y);
                } else {
                    previewBitmap.eraseColor(Color.TRANSPARENT);
                    drawShape(previewCanvas, startX, startY, x, y);
                }
                break;


            case MotionEvent.ACTION_UP:

                // 🔹 Stop dragging
                if (isDraggingImage) {
                    isDraggingImage = false;
                    return true;
                }

                // 🔹 Commit drawing
                if (mode == Mode.FREE) {
                    drawCanvas.drawPath(path, paint);
                } else {
                    drawShape(drawCanvas, startX, startY, x, y);
                    previewBitmap.eraseColor(Color.TRANSPARENT);
                }

                path.reset();
                break;
        }

        invalidate();
        return true;
    }

    private void drawShape(Canvas canvas, float startX, float startY, float x, float y) {
        switch (mode) {
            case LINE:
                canvas.drawLine(startX, startY, x, y, paint);
                break;
            case RECT:
                canvas.drawRect(startX, startY, x, y, paint);
                break;
            case CIRCLE:
                float r = (float) Math.hypot(x - startX, y - startY);
                canvas.drawCircle(startX, startY, r, paint);
                break;
            case OVAL:
                canvas.drawOval(startX, startY, x, y, paint);
                break;
            case TRIANGLE:
                Path tri = new Path();
                tri.moveTo(startX, startY);
                tri.lineTo(x, y);
                tri.lineTo(startX * 2 - x, y);
                tri.close();
                canvas.drawPath(tri, paint);
                break;
        }
    }

    public void clearCanvas() {

        // Remove drawing
        if (drawCanvas != null)
            drawCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        if (previewBitmap != null)
            previewBitmap.eraseColor(Color.TRANSPARENT);

        // Remove inserted image
        insertedImage = null;
        isDraggingImage = false;

        // Reset base to plain white board
        if (baseBitmap != null) {
            Canvas canvas = new Canvas(baseBitmap);
            canvas.drawColor(Color.WHITE);
        }

        invalidate();
    }


    // ================= CONTROLS =================
    public void setColor(int c) { color = c; }
    public void setBrushSize(float s) { stroke = s; }
    public void enableEraser() { currentTool = Tool.ERASER; }
    public void enableHighlighter() { currentTool = Tool.HIGHLIGHT; }
    public void penTool() { currentTool = Tool.PEN; }

    public void freeDraw() { mode = Mode.FREE; penTool(); }
    public void rectangle() { mode = Mode.RECT; penTool(); }
    public void circle() { mode = Mode.CIRCLE; penTool(); }
    public void line() { mode = Mode.LINE; penTool(); }
    public void oval() { mode = Mode.OVAL; penTool(); }
    public void triangle() { mode = Mode.TRIANGLE; penTool(); }

    // ================= PDF BITMAP =================
    public void setPdfBitmap(Bitmap bitmap) {

        baseBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true);

        drawBitmap = Bitmap.createBitmap(
                baseBitmap.getWidth(),
                baseBitmap.getHeight(),
                Bitmap.Config.ARGB_8888
        );

        previewBitmap = Bitmap.createBitmap(
                baseBitmap.getWidth(),
                baseBitmap.getHeight(),
                Bitmap.Config.ARGB_8888
        );

        drawCanvas = new Canvas(drawBitmap);
        previewCanvas = new Canvas(previewBitmap);

        invalidate();
    }

    public Bitmap getFinalBitmap() {
        Bitmap result = baseBitmap.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(result);

        if (insertedImage != null) {
            canvas.drawBitmap(insertedImage, imageX, imageY, null);
        }

        canvas.drawBitmap(drawBitmap, 0, 0, null);

        return result;
    }
}

