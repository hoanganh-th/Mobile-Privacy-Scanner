package com.example.mobileprivacyscanner.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.ui.adapter.StatsGroupAdapter
import com.example.mobileprivacyscanner.ui.adapter.TrackerAppListAdapter
import com.example.mobileprivacyscanner.data.StatGroup
import com.example.mobileprivacyscanner.databinding.BottomSheetTrackerAppsBinding
import com.example.mobileprivacyscanner.databinding.FragmentStatsBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.example.mobileprivacyscanner.viewmodel.DashboardViewModel

// Hiển thị danh sách tracker và app chứa tracker.
class StatsFragment : Fragment() {

    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    private lateinit var trackerAdapter: StatsGroupAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupAdapter()
        observeViewModel()
    }

    private fun setupAdapter() {
        trackerAdapter = StatsGroupAdapter { group ->
            showTrackerAppsBottomSheet(group)
        }
        binding.rvTrackerStats.apply {
            adapter = trackerAdapter
            layoutManager = LinearLayoutManager(requireContext())
            isNestedScrollingEnabled = false
        }
    }

    private fun observeViewModel() {
        viewModel.lastScanTime.observe(viewLifecycleOwner) { time ->
            binding.tvStatsSubtitle.text = if (time.isNullOrEmpty()) {
                "Hãy quét thiết bị ở tab Home trước"
            } else {
                "Tổng hợp từ lần quét: $time"
            }
        }

        viewModel.stats.observe(viewLifecycleOwner) { stats ->
            if (stats == null) {
                binding.layoutEmptyState.visibility = View.VISIBLE
                binding.layoutStatsContent.visibility = View.GONE
                return@observe
            }

            binding.layoutEmptyState.visibility = View.GONE
            binding.layoutStatsContent.visibility = View.VISIBLE

            binding.tvUniqueTrackersCount.text = stats.trackerStats.size.toString()
            trackerAdapter.submitList(stats.trackerStats)
        }
    }

    // Hiển thị BottomSheet liệt kê đầy đủ app chứa tracker được chọn.
    private fun showTrackerAppsBottomSheet(group: StatGroup) {
        val dialog = BottomSheetDialog(requireContext()).apply {
            // Màu nền bo tròn góc trên
            window?.setDimAmount(0.5f)
        }

        val sheetBinding = BottomSheetTrackerAppsBinding.inflate(
            LayoutInflater.from(requireContext())
        )

        sheetBinding.tvBottomSheetTrackerName.text = group.name
        sheetBinding.tvBottomSheetCount.text = "${group.appCount} app"

        val appAdapter = TrackerAppListAdapter()
        sheetBinding.rvBottomSheetApps.apply {
            adapter = appAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
        appAdapter.submitList(group.appNames)

        dialog.setContentView(sheetBinding.root)
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
