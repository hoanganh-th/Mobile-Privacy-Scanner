package com.example.mobileprivacyscanner.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.viewmodel.DashboardViewModel
import com.example.mobileprivacyscanner.viewmodel.DeviceScanStats
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.viewmodel.ScanState
import com.example.mobileprivacyscanner.ui.adapter.TopAppAdapter
import com.example.mobileprivacyscanner.databinding.FragmentDashboardBinding
import com.google.android.material.snackbar.Snackbar

// Màn hình home
class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    private lateinit var topPermAdapter: TopAppAdapter
    private lateinit var topTrackerAdapter: TopAppAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupAdapters()
        setupListeners()
        observeViewModel()
    }

    private fun setupAdapters() {
        topPermAdapter = TopAppAdapter(
            badgeDrawableRes = R.drawable.bg_badge_red,
            countLabel = "quyền",
            getCount = { it.dangerousPermCount }
        )
        topTrackerAdapter = TopAppAdapter(
            badgeDrawableRes = R.drawable.bg_badge_orange,
            countLabel = "trackers",
            getCount = { it.trackerCount }
        )
        binding.rvTopPermApps.apply {
            adapter = topPermAdapter
            layoutManager = LinearLayoutManager(requireContext())
            isNestedScrollingEnabled = false
        }
        binding.rvTopTrackerApps.apply {
            adapter = topTrackerAdapter
            layoutManager = LinearLayoutManager(requireContext())
            isNestedScrollingEnabled = false
        }
    }

    private fun setupListeners() {
        binding.btnScan.setOnClickListener {
            viewModel.startScan()
        }
    }

    private fun observeViewModel() {



        // Last scan time
        viewModel.lastScanTime.observe(viewLifecycleOwner) { time ->
            binding.tvLastScan.text = if (time.isNullOrEmpty()) {
                "Chưa quét lần nào"
            } else {
                "Quét lần cuối: $time"
            }
        }

        // Trạng thái scan
        viewModel.scanState.observe(viewLifecycleOwner) { state ->
            when (state) {
                ScanState.IDLE, ScanState.DONE, ScanState.ERROR -> {
                    binding.btnScan.isEnabled = true
                    binding.btnScan.visibility = View.VISIBLE
                    binding.layoutCircularProgress.visibility = View.GONE
                }
                ScanState.SCANNING -> {
                    binding.btnScan.isEnabled = false
                    binding.btnScan.visibility = View.INVISIBLE
                    binding.layoutCircularProgress.visibility = View.VISIBLE
                    // Xóa kết quả scan trước đó
                    binding.layoutStats.visibility = View.GONE
                    binding.layoutTopPerms.visibility = View.GONE
                    binding.layoutTopTrackers.visibility = View.GONE
                }
                null -> { /* no-op */ }
            }
        }

        // Circular progress — cập nhật % khi scan
        viewModel.scanProgress.observe(viewLifecycleOwner) { (done, total) ->
            if (total > 0) {
                val percent = (done * 100 / total).coerceIn(0, 100)
                binding.circularProgress.setProgressCompat(percent, true)
                binding.tvProgressPercent.text = "$percent%"
            }
        }

        // Kết quả scan
        viewModel.stats.observe(viewLifecycleOwner) { stats ->
            stats ?: return@observe
            showStats(stats)
        }

        // Lỗi
        viewModel.errorMessage.observe(viewLifecycleOwner) { msg ->
            msg ?: return@observe
            Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun showStats(stats: DeviceScanStats) {
        binding.layoutStats.visibility = View.VISIBLE
        binding.tvTotalApps.text = stats.totalAppsScanned.toString()
        binding.tvTotalDangerousPerms.text = stats.totalDangerousPerms.toString()
        binding.tvTotalTrackers.text = stats.totalTrackers.toString()

        if (stats.topPermApps.isNotEmpty()) {
            binding.layoutTopPerms.visibility = View.VISIBLE
            topPermAdapter.submitList(stats.topPermApps)
        }
        if (stats.topTrackerApps.isNotEmpty()) {
            binding.layoutTopTrackers.visibility = View.VISIBLE
            topTrackerAdapter.submitList(stats.topTrackerApps)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
