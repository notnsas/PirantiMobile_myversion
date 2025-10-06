package com.nouzen.siaprak.guru.fragment.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class RecentActivityAdapter(
    private val activities: List<RecentActivity>,
    private val onItemClick: (RecentActivity) -> Unit
) : RecyclerView.Adapter<RecentActivityAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivActivityIcon: ImageView = view.findViewById(R.id.ivActivityIcon)
        val tvStudentName: TextView = view.findViewById(R.id.tvStudentName)
        val tvActivityDescription: TextView = view.findViewById(R.id.tvActivityDescription)
        val tvActivityTime: TextView = view.findViewById(R.id.tvActivityTime)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_recent_activity, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val activity = activities[position]

        // Set student name
        holder.tvStudentName.text = activity.studentName

        // Set description and icon based on type
        when (activity.type) {
            "report" -> {
                val title = if (activity.title?.isNotEmpty() == true) activity.title else "Laporan Akhir"
                holder.tvActivityDescription.text = "Laporan: $title"
                holder.ivActivityIcon.setImageResource(R.drawable.ic_report)
                holder.ivActivityIcon.background = ContextCompat.getDrawable(
                    holder.itemView.context,
                    R.drawable.circle_background_primary
                )
            }
            "notification" -> {
                // For notifications, show the description directly
                holder.tvActivityDescription.text = activity.description
                holder.ivActivityIcon.setImageResource(R.drawable.ic_notification)
                holder.ivActivityIcon.background = ContextCompat.getDrawable(
                    holder.itemView.context,
                    R.drawable.circle_background_primary
                )
            }
            else -> {
                holder.tvActivityDescription.text = activity.description
                holder.ivActivityIcon.setImageResource(R.drawable.ic_notification)
                holder.ivActivityIcon.background = ContextCompat.getDrawable(
                    holder.itemView.context,
                    R.drawable.circle_background_primary
                )
            }
        }

        // Set relative time
        holder.tvActivityTime.text = getRelativeTimeSpan(activity.timestamp)

        // Set click listener
        holder.itemView.setOnClickListener {
            onItemClick(activity)
        }
    }

    override fun getItemCount() = activities.size

    // Helper method to format the timestamp into a relative time string
    private fun getRelativeTimeSpan(date: Date): String {
        val now = Date()
        val diffInMillis = now.time - date.time

        // Convert to appropriate time units
        return when {
            diffInMillis < TimeUnit.MINUTES.toMillis(1) -> {
                "Baru saja"
            }
            diffInMillis < TimeUnit.HOURS.toMillis(1) -> {
                val minutes = TimeUnit.MILLISECONDS.toMinutes(diffInMillis)
                "$minutes menit yang lalu"
            }
            diffInMillis < TimeUnit.DAYS.toMillis(1) -> {
                val hours = TimeUnit.MILLISECONDS.toHours(diffInMillis)
                "$hours jam yang lalu"
            }
            diffInMillis < TimeUnit.DAYS.toMillis(7) -> {
                val days = TimeUnit.MILLISECONDS.toDays(diffInMillis)
                "$days hari yang lalu"
            }
            else -> {
                // For older dates, use the actual date format
                val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                formatter.format(date)
            }
        }
    }
}