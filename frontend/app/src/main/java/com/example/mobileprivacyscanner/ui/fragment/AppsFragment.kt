package com.example.mobileprivacyscanner.ui.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.ui.result.AnalysisResultActivity
import com.example.mobileprivacyscanner.ui.adapter.AppAdapter
import com.example.mobileprivacyscanner.viewmodel.AppViewModel
import com.example.mobileprivacyscanner.viewmodel.MainAnalysisViewModel
import com.example.mobileprivacyscanner.ui.result.QuickAnalysisActivity
import com.example.mobileprivacyscanner.data.QuickAnalysisResult
import com.example.mobileprivacyscanner.databinding.FragmentAppsBinding
import com.google.gson.Gson


// AppsFragment — tab Apps: hiển thị danh sách app đã cài, có nút phân tích.
class AppsFragment : Fragment() {

    private var _binding: FragmentAppsBinding? = null
    private val binding get() = _binding!!

    private val appViewModel: AppViewModel by viewModels()
    private val analysisViewModel: MainAnalysisViewModel by activityViewModels()

    private lateinit var appAdapter: AppAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAppsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        observeViewModels()
    }

    private fun setupRecyclerView() {
        appAdapter = AppAdapter(
            onItemClick = { /* no-op */ },
            onAnalyzeClick = { packageName ->
                analysisViewModel.analyzeApp(packageName)
            },
            onQuickAnalyzeClick = { packageName ->
                analysisViewModel.quickAnalyzeApp(packageName)
            }
        )
        binding.appsRecyclerView.apply {
            adapter = appAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
    }

    private fun observeViewModels() {
        appViewModel.appList.observe(viewLifecycleOwner) { apps ->
            if (apps.isEmpty()) {
                binding.noAppsText.visibility = View.VISIBLE
                binding.appsRecyclerView.visibility = View.GONE
            } else {
                binding.noAppsText.visibility = View.GONE
                binding.appsRecyclerView.visibility = View.VISIBLE
                appAdapter.submitList(apps)
            }
        }

        appViewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.loadingProgressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        }

        analysisViewModel.isAnalyzing.observe(viewLifecycleOwner) { isAnalyzing ->
            binding.analysisLoadingLayout.visibility = if (isAnalyzing) View.VISIBLE else View.GONE
        }

        analysisViewModel.scanReport.observe(viewLifecycleOwner) { report ->
            report ?: return@observe
            val json = Gson().toJson(report)
            val intent = Intent(requireContext(), AnalysisResultActivity::class.java)
            intent.putExtra(AnalysisResultActivity.EXTRA_SCAN_REPORT_JSON, json)
            startActivity(intent)
        }

        analysisViewModel.quickAnalysisResult.observe(viewLifecycleOwner) { result ->
            result ?: return@observe
            val json = Gson().toJson(result)
            val intent = Intent(requireContext(), QuickAnalysisActivity::class.java)
            intent.putExtra(QuickAnalysisResult.EXTRA_JSON, json)
            startActivity(intent)
            analysisViewModel.clearQuickResult()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
