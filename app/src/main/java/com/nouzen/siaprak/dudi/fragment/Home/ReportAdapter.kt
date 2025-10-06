package com.nouzen.siaprak.dudi.fragment.Home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R


class ReportAdapter(
    private val reportsList: List<Report>,
    private val listener: OnReportClickListener
) : RecyclerView.Adapter<ReportAdapter.ReportViewHolder>() {

    interface OnReportClickListener {
        fun onReportClick(report: Report)
        fun onViewReportClick(report: Report)
        fun onDownloadReportClick(report: Report)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReportViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_report, parent, false)
        return ReportViewHolder(view)
    }

    override fun onBindViewHolder(holder: ReportViewHolder, position: Int) {
        val report = reportsList[position]
        holder.bind(report)
    }

    override fun getItemCount(): Int = reportsList.size

    inner class ReportViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvReportTitle: TextView = itemView.findViewById(R.id.tvReportTitle)
        private val tvStudentName: TextView = itemView.findViewById(R.id.tvStudentName)
        private val tvUploadDate: TextView = itemView.findViewById(R.id.tvUploadDate)
        private val tvReportDescription: TextView = itemView.findViewById(R.id.tvReportDescription)
        private val btnDownloadReport: Button = itemView.findViewById(R.id.btnDownloadReport)

        fun bind(report: Report) {
            tvReportTitle.text = report.title
            tvStudentName.text = report.studentName
            tvUploadDate.text = report.getFormattedDate()

            // Show "tidak ada deskripsi" if description is empty or null
            tvReportDescription.text = if (report.description.isNullOrEmpty()) {
                "Tidak ada deskripsi"
            } else {
                report.description
            }

            // Set click listeners
            itemView.setOnClickListener {
                listener.onReportClick(report)
            }

            btnDownloadReport.setOnClickListener {
                listener.onDownloadReportClick(report)
            }
        }
    }
}