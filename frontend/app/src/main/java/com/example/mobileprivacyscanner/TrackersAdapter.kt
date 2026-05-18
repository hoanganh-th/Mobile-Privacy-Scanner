package com.example.mobileprivacyscanner

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.databinding.ItemTrackerBinding

/**
 * RecyclerView Adapter for displaying detected tracker SDKs.
 *
 * Each item shows the tracker name, category badge, package signature, and
 * the count of matched DEX classes (as evidence strength).
 */
class TrackersAdapter : RecyclerView.Adapter<TrackersAdapter.TrackerViewHolder>() {

    private var trackers: List<TrackerInfo> = emptyList()

    fun submitList(newList: List<TrackerInfo>) {
        trackers = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrackerViewHolder {
        val binding = ItemTrackerBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TrackerViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TrackerViewHolder, position: Int) {
        holder.bind(trackers[position])
    }

    override fun getItemCount(): Int = trackers.size

    inner class TrackerViewHolder(
        private val binding: ItemTrackerBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(tracker: TrackerInfo) {
            binding.trackerName.text = tracker.name
            binding.trackerCategory.text = tracker.category.displayName
            binding.trackerSignature.text = tracker.packageSignature
            binding.trackerEvidenceCount.text =
                binding.root.context.getString(R.string.tracker_classes_matched, tracker.matchCount)

            // Category badge background colour
            val badgeColor = when (tracker.category) {
                TrackerCategory.ANALYTICS      -> R.color.tracker_analytics
                TrackerCategory.ADVERTISING    -> R.color.tracker_advertising
                TrackerCategory.CRASH_REPORTING -> R.color.tracker_crash
                TrackerCategory.FINGERPRINTING -> R.color.tracker_fingerprinting
                TrackerCategory.PROFILING      -> R.color.tracker_profiling
                TrackerCategory.LOCATION       -> R.color.tracker_location
                TrackerCategory.SOCIAL         -> R.color.tracker_social
                TrackerCategory.UNKNOWN        -> R.color.tracker_unknown
            }
            binding.trackerCategory.setBackgroundResource(R.drawable.bg_tracker_badge)
            binding.trackerCategory.backgroundTintList =
                android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(binding.root.context, badgeColor)
                )
        }
    }
}
