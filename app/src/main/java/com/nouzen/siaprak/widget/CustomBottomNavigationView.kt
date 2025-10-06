package com.nouzen.siaprak.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.nouzen.siaprak.R

class CustomBottomNavigationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : BottomNavigationView(context, attrs, defStyleAttr) {

    private val indicatorPaint = Paint().apply {
        isAntiAlias = true
    }

    private val indicatorRect = RectF()
    private var selectedItemPosition = 0
    private var indicatorWidth = 0f
    private var indicatorMargin = 0f
    private var indicatorHeight = 0f

    // Menyimpan posisi indikator saat ini dan target posisi
    private var currentIndicatorPosition = 0f
    private var targetIndicatorPosition = 0f
    private var animator: ValueAnimator? = null

    init {
        // Mengambil warna dari color.xml
        indicatorPaint.color = context.getColor(R.color.primary_color)

        // Mengatur ukuran dan margin indikator
        indicatorWidth = dpToPx(20f)
        indicatorMargin = dpToPx(8f)
        indicatorHeight = dpToPx(3f)

        // Listener untuk mengubah posisi indikator
        setOnItemSelectedListener { item ->
            val oldPosition = selectedItemPosition

            // Mencari indeks menu item yang dipilih
            val menu = menu
            for (i in 0 until menu.size()) {
                if (menu.getItem(i).itemId == item.itemId) {
                    selectedItemPosition = i
                    break
                }
            }

            if (oldPosition != selectedItemPosition) {
                // Animasikan perubahan indikator jika posisinya berubah
                animateIndicator(oldPosition, selectedItemPosition)
            }

            // Panggil listener yang akan ditetapkan oleh pengguna
            onNavigationItemSelectedListener?.onNavigationItemSelected(item) ?: false
        }

        // Menunggu sampai layout selesai di-draw baru menentukan posisi indikator awal
        post {
            updateIndicatorPosition(selectedItemPosition, false)
            invalidate()
        }
    }

    // Property untuk menyimpan listener yang ditetapkan oleh pengguna
    private var onNavigationItemSelectedListener: OnItemSelectedListener? = null

    // Override metode untuk menyetel listener
    override fun setOnItemSelectedListener(listener: OnItemSelectedListener?) {
        onNavigationItemSelectedListener = listener
        if (listener == null) {
            super.setOnItemSelectedListener(null)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Gambar indikator pada posisi yang tepat
        if (width > 0 && height > 0) {
            indicatorRect.left = currentIndicatorPosition - indicatorWidth / 2
            indicatorRect.right = currentIndicatorPosition + indicatorWidth / 2
            indicatorRect.top = height - indicatorHeight - indicatorMargin
            indicatorRect.bottom = height - indicatorMargin

            // Menggambar indikator dengan sudut rounded
            canvas.drawRoundRect(indicatorRect, indicatorHeight/2, indicatorHeight/2, indicatorPaint)
        }
    }

    private fun updateIndicatorPosition(position: Int, animate: Boolean = true) {
        if (width == 0) return // Pastikan view sudah diukur

        val itemWidth = width / max(1, menu.size())
        targetIndicatorPosition = itemWidth * (position + 0.5f) // Tengah item

        if (!animate) {
            // Langsung set posisi tanpa animasi
            currentIndicatorPosition = targetIndicatorPosition
            invalidate()
            return
        }

        // Berhenti animasi yang berjalan
        animator?.cancel()

        // Buat animasi baru
        animator = ValueAnimator.ofFloat(currentIndicatorPosition, targetIndicatorPosition).apply {
            duration = 300
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { animation ->
                currentIndicatorPosition = animation.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun animateIndicator(fromPosition: Int, toPosition: Int) {
        updateIndicatorPosition(toPosition, true)
    }

    private fun dpToPx(dp: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics
        )
    }

    private fun max(a: Int, b: Int): Int {
        return if (a > b) a else b
    }
}