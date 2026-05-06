"""
processor/data_category_detector.py

Two-tier pipeline phân tích privacy policy:
  Tầng 1 — BERT multi-label inference  → phát hiện data category
  Tầng 2 — Keyword matching            → phát hiện Android permission cụ thể

Pipeline flow (permission-centric):
  1.1  BERT inference (batched) → score matrix [N × num_labels]
  1.2  Top-K selection per label
  1.3  Permission keyword matching + per-keyword negation check
  1.4  Label-level keyword matching + negation check (fallback)
  1.5  Status assignment (permission-level → label-level)

Output: DataCategoryResult (đủ tất cả labels) phục vụ downstream so sánh
        với actual app permissions để tìm inconsistency.
"""

import json
import logging
import re
from pathlib import Path
from typing import Dict, List, Tuple, Optional

import torch
from transformers import BertTokenizer, BertForSequenceClassification

from app.schemas.response import (
    DataCategoryResult,
    LabelResult,
    LabelLevelResult,
    PermissionResult,
)

logger = logging.getLogger(__name__)

# ---------------------------------------------------------------------------
# Constants
# ---------------------------------------------------------------------------

THRESHOLD = 0.5               # ngưỡng score cho cả label-level và sentence selection
TOP_K = 5                     # số câu candidate tối đa per label
NEGATION_WINDOW = 40          # ký tự trước keyword để check negation (substring window)
BATCH_SIZE = 64               # batch inference khi policy dài

# Negation cues — dùng cho substring matching
NEGATION_CUES = [
    "do not", "does not", "did not", "will not", "would not",
    "should not", "could not", "has not", "have not",
    "don't", "doesn't", "didn't", "won't", "wouldn't",
    "shouldn't", "couldn't", "hasn't", "haven't",
    "not", "never", "no", "nor", "without", "cannot", "can't",
]

# Default paths (relative to project root)
_PROJECT_ROOT = Path(__file__).resolve().parents[2]
_DEFAULT_MODEL_PATH = _PROJECT_ROOT / "model"
_DEFAULT_KEYWORD_MAP_PATH = _PROJECT_ROOT / "data" / "nlp_keyword_map.json"


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def _load_keyword_map(path: Path) -> dict:
    """Load keyword map JSON, bỏ qua key _meta."""
    if not path.exists():
        raise FileNotFoundError(f"Keyword map not found: {path}")
    with path.open(encoding="utf-8") as f:
        raw = json.load(f)
    return {k: v for k, v in raw.items() if not k.startswith("_")}


def _is_negated(text: str, keyword: str) -> bool:
    """
    Kiểm tra keyword có bị negation hay không bằng substring window đơn giản.

    Nhìn NEGATION_WINDOW ký tự trước vị trí keyword trong text.
    Nếu trong window đó chứa negation cue → keyword bị negated.

    Args:
        text: câu lowercase
        keyword: keyword lowercase đã match

    Returns:
        True nếu keyword bị negation.
    """
    idx = text.find(keyword)
    if idx < 0:
        return False

    # Lấy substring window trước keyword
    window_start = max(0, idx - NEGATION_WINDOW)
    window = text[window_start:idx]

    for cue in NEGATION_CUES:
        if cue in window:
            return True

    return False


def _assign_permission_status(
    pos_sentences: List[str],
    neg_sentences: List[str],
) -> Tuple[str, List[str], List[str]]:
    """
    Gán status cho 1 permission dựa trên positive/negative evidence.

    Rules:
        pos ≠ ∅, neg = ∅  → "collected"  (evidence = pos)
        pos = ∅, neg ≠ ∅  → "denied"     (negated_evidence = neg)
        pos ≠ ∅, neg ≠ ∅  → "unclear"    (conflict → clean output)
        pos = ∅, neg = ∅  → "unclear"    (fallback)

    Returns: (status, evidence, negated_evidence)
    """
    has_pos = len(pos_sentences) > 0
    has_neg = len(neg_sentences) > 0

    if has_pos and not has_neg:
        return "collected", pos_sentences, []
    elif not has_pos and has_neg:
        return "denied", [], neg_sentences
    elif has_pos and has_neg:
        return "unclear", [], []   # conflict → clean output
    else:
        return "unclear", [], []   # no evidence at all


def _assign_label_status(
    permission_results: List[PermissionResult],
    label_pos_sentences: List[str],
    label_neg_sentences: List[str],
    bert_detected: bool,
) -> LabelLevelResult:
    """
    Gán status cho label theo priority:
      1. Nếu có permission results → derive từ permission statuses
      2. Nếu không → dựa vào label_keywords + negation
      3. Nếu chỉ BERT → "unclear"
      4. Nếu không có gì → "not_mentioned"

    Returns: LabelLevelResult
    """
    # --- Priority 1: derive từ permission statuses ---
    if permission_results:
        statuses = {p.status for p in permission_results}

        if "collected" in statuses:
            # Lấy evidence từ các permission collected
            evidence = []
            for p in permission_results:
                if p.status == "collected":
                    evidence.extend(p.evidence)
            return LabelLevelResult(
                status="mentioned",
                evidence=list(dict.fromkeys(evidence)),  # deduplicate giữ thứ tự
                negated_evidence=[],
            )

        if statuses == {"denied"}:
            neg_evidence = []
            for p in permission_results:
                neg_evidence.extend(p.negated_evidence)
            return LabelLevelResult(
                status="denied",
                evidence=[],
                negated_evidence=list(dict.fromkeys(neg_evidence)),
            )

        # Có "unclear" hoặc mix → unclear
        return LabelLevelResult(
            status="unclear",
            evidence=[],
            negated_evidence=[],
        )

    # --- Priority 2: label-level keywords ---
    has_label_pos = len(label_pos_sentences) > 0
    has_label_neg = len(label_neg_sentences) > 0

    if has_label_pos and not has_label_neg:
        return LabelLevelResult(
            status="mentioned",
            evidence=label_pos_sentences,
            negated_evidence=[],
        )

    if not has_label_pos and has_label_neg:
        return LabelLevelResult(
            status="denied",
            evidence=[],
            negated_evidence=label_neg_sentences,
        )

    if has_label_pos and has_label_neg:
        return LabelLevelResult(
            status="unclear",
            evidence=[],
            negated_evidence=[],
        )

    # --- Priority 3: BERT detect nhưng không keyword ---
    if bert_detected:
        return LabelLevelResult(
            status="unclear",
            evidence=[],
            negated_evidence=[],
        )

    # --- Priority 4: hoàn toàn không detect ---
    return LabelLevelResult(
        status="not_mentioned",
        evidence=[],
        negated_evidence=[],
    )


# ---------------------------------------------------------------------------
# DataCategoryDetector
# ---------------------------------------------------------------------------

class DataCategoryDetector:
    """
    Phân tích privacy policy sentences → DataCategoryResult.

    Sử dụng:
        detector = DataCategoryDetector()        # load model + keyword map 1 lần
        result = detector.analyze(sentences)      # gọi mỗi request
    """

    def __init__(
        self,
        model_path: Optional[str] = None,
        keyword_map_path: Optional[str] = None,
    ):
        model_dir = Path(model_path) if model_path else _DEFAULT_MODEL_PATH
        kw_path = Path(keyword_map_path) if keyword_map_path else _DEFAULT_KEYWORD_MAP_PATH

        # --- Load BERT model ---
        logger.info("Loading BERT model from %s ...", model_dir)
        self.tokenizer = BertTokenizer.from_pretrained(str(model_dir))
        self.model = BertForSequenceClassification.from_pretrained(str(model_dir))
        self.model.eval()

        self.device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
        self.model.to(self.device)
        logger.info("BERT model loaded on %s", self.device)

        # --- Label names từ model config (giữ thứ tự index) ---
        id2label = self.model.config.id2label
        self.label_names: List[str] = [
            id2label[str(i)] for i in range(len(id2label))
        ]
        self.num_labels = len(self.label_names)
        logger.info("Labels (%d): %s", self.num_labels, self.label_names)

        # --- Load keyword map ---
        self.keyword_map = _load_keyword_map(kw_path)
        self._keyword_map_path = kw_path

    # ------------------------------------------------------------------
    # Public: reload keyword map (hot-reload, không cần restart)
    # ------------------------------------------------------------------

    def reload_keyword_map(self, path: Optional[str] = None) -> None:
        """Reload keyword map từ disk. Dùng khi data team cập nhật JSON."""
        kw_path = Path(path) if path else self._keyword_map_path
        self.keyword_map = _load_keyword_map(kw_path)
        logger.info("Keyword map reloaded from %s", kw_path)

    # ------------------------------------------------------------------
    # Public: main entry point
    # ------------------------------------------------------------------

    def analyze(self, sentences: List[str]) -> DataCategoryResult:
        """
        Phân tích danh sách câu từ privacy policy.

        Args:
            sentences: Danh sách câu đã qua policy_processor.

        Returns:
            DataCategoryResult luôn chứa đủ tất cả labels.
        """
        if not sentences:
            return self._empty_result()

        # Tầng 1.1 — Full BERT inference
        scores = self._infer(sentences)  # [N × num_labels]

        # Per-label processing
        detected_labels: Dict[str, LabelResult] = {}
        for col_idx, label in enumerate(self.label_names):
            detected_labels[label] = self._process_label(
                label, col_idx, sentences, scores
            )

        return DataCategoryResult(detected_labels=detected_labels)

    # ------------------------------------------------------------------
    # Tầng 1.1 — BERT Inference (batched)
    # ------------------------------------------------------------------

    def _infer(self, sentences: List[str]) -> torch.Tensor:
        """
        Chạy BERT inference trên toàn bộ sentences.
        Batching nếu N > BATCH_SIZE để tránh OOM.

        Returns: Tensor [N × num_labels] (xác suất sau sigmoid), trên CPU.
        """
        all_probs = []

        for start in range(0, len(sentences), BATCH_SIZE):
            batch = sentences[start : start + BATCH_SIZE]
            inputs = self.tokenizer(
                batch,
                padding=True,
                truncation=True,
                max_length=512,
                return_tensors="pt",
            ).to(self.device)

            with torch.no_grad():
                logits = self.model(**inputs).logits   # [B × num_labels]
                probs = torch.sigmoid(logits)          # [B × num_labels]

            all_probs.append(probs.cpu())

        return torch.cat(all_probs, dim=0)  # [N × num_labels]

    # ------------------------------------------------------------------
    # Per-label processing
    # ------------------------------------------------------------------

    def _process_label(
        self,
        label: str,
        col_idx: int,
        sentences: List[str],
        scores: torch.Tensor,
    ) -> LabelResult:
        """Xử lý trọn vẹn 1 label: selection → permission detection → label fallback."""

        col_scores = scores[:, col_idx]  # [N]

        # --- Bước 1.2: Top-K selection ---
        candidates = self._select_top_k(sentences, col_scores)

        # Nếu không có câu nào >= THRESHOLD → not detected
        if not candidates:
            max_score = col_scores.max().item()
            return LabelResult(
                label=label,
                detected=False,
                confidence=max_score,
                permissions=[],
                label_level=LabelLevelResult(
                    status="not_mentioned",
                    evidence=[],
                    negated_evidence=[],
                ),
            )

        # --- Confidence (max score từ candidates) ---
        confidence = candidates[0][1]  # đã sort desc

        # --- Bước 1.3: Permission-level keyword matching + negation ---
        permission_results = self._detect_permissions_with_negation(
            label, candidates
        )

        # --- Bước 1.4: Label-level keyword matching + negation ---
        label_pos, label_neg = self._check_label_keywords(
            label, candidates
        )

        # --- Bước 1.5: Assign label status ---
        label_level = _assign_label_status(
            permission_results, label_pos, label_neg,
            bert_detected=True,
        )

        return LabelResult(
            label=label,
            detected=True,
            confidence=confidence,
            permissions=permission_results,
            label_level=label_level,
        )

    # ------------------------------------------------------------------
    # Bước 1.2 — Top-K Selection
    # ------------------------------------------------------------------

    @staticmethod
    def _select_top_k(
        sentences: List[str],
        col_scores: torch.Tensor,
    ) -> List[Tuple[str, float]]:
        """
        Lọc câu >= THRESHOLD, sort desc, giữ tối đa TOP_K.
        Returns: [(sentence, score), ...] đã sort.
        """
        mask = col_scores >= THRESHOLD
        if not mask.any():
            return []

        indices = mask.nonzero(as_tuple=True)[0]
        selected_scores = col_scores[indices]

        # Sort descending
        sorted_order = selected_scores.argsort(descending=True)
        top_indices = sorted_order[:TOP_K]

        result = []
        for idx in top_indices:
            orig_idx = indices[idx].item()
            score = col_scores[orig_idx].item()
            result.append((sentences[orig_idx], score))

        return result

    # ------------------------------------------------------------------
    # Bước 1.3 — Permission Detection (permission-centric + per-keyword negation)
    # ------------------------------------------------------------------

    def _detect_permissions_with_negation(
        self,
        label: str,
        candidates: List[Tuple[str, float]],
    ) -> List[PermissionResult]:
        """
        Permission-centric pipeline:
          1. Với mỗi permission, tìm keyword match trong candidates
          2. Với mỗi keyword match, check negation (per keyword)
          3. Classify thành positive hoặc negative evidence
          4. Assign status per permission

        Returns: List[PermissionResult] (chỉ chứa permissions có keyword match)
        """
        label_config = self.keyword_map.get(label)
        if not label_config:
            return []

        perm_entries = label_config.get("analysis_permissions", [])
        results: List[PermissionResult] = []

        for perm_entry in perm_entries:
            perm_name = perm_entry["permission"]
            data_keywords = perm_entry.get("data_keywords", [])

            pos_sentences: List[str] = []
            neg_sentences: List[str] = []
            max_score = 0.0

            for sent, score in candidates:
                sent_lower = sent.lower()

                # Tìm keyword match trong câu
                for kw in data_keywords:
                    kw_lower = kw.lower()
                    if kw_lower not in sent_lower:
                        continue

                    # Keyword match! Check negation cho keyword này
                    if _is_negated(sent_lower, kw_lower):
                        if sent not in neg_sentences:
                            neg_sentences.append(sent)
                    else:
                        if sent not in pos_sentences:
                            pos_sentences.append(sent)

                    max_score = max(max_score, score)
                    break  # 1 keyword match per sentence per permission là đủ

            # Chỉ tạo result nếu có ít nhất 1 keyword match
            if pos_sentences or neg_sentences:
                status, evidence, negated_evidence = _assign_permission_status(
                    pos_sentences, neg_sentences
                )
                results.append(PermissionResult(
                    name=perm_name,
                    status=status,
                    confidence=round(max_score, 4),
                    evidence=evidence,
                    negated_evidence=negated_evidence,
                ))

        return results

    # ------------------------------------------------------------------
    # Bước 1.4 — Label-level Keyword Check (coarse-level fallback)
    # ------------------------------------------------------------------

    def _check_label_keywords(
        self,
        label: str,
        candidates: List[Tuple[str, float]],
    ) -> Tuple[List[str], List[str]]:
        """
        Kiểm tra label_keywords (coarse) trong candidates.
        Tách thành positive/negative sentences dựa trên negation.

        Returns: (positive_sentences, negative_sentences)
        """
        label_config = self.keyword_map.get(label)
        if not label_config:
            return [], []

        label_kws = label_config.get("label_keywords", [])
        if not label_kws:
            return [], []

        pos_sentences: List[str] = []
        neg_sentences: List[str] = []

        for sent, _score in candidates:
            sent_lower = sent.lower()

            for kw in label_kws:
                kw_lower = kw.lower()
                if kw_lower not in sent_lower:
                    continue

                # Keyword match → check negation
                if _is_negated(sent_lower, kw_lower):
                    if sent not in neg_sentences:
                        neg_sentences.append(sent)
                else:
                    if sent not in pos_sentences:
                        pos_sentences.append(sent)

                break  # 1 keyword match per sentence là đủ

        return pos_sentences, neg_sentences

    # ------------------------------------------------------------------
    # Helpers
    # ------------------------------------------------------------------

    def _empty_result(self) -> DataCategoryResult:
        """Trả về DataCategoryResult rỗng (khi không có sentences)."""
        detected_labels = {}
        for label in self.label_names:
            detected_labels[label] = LabelResult(
                label=label,
                detected=False,
                confidence=0.0,
                permissions=[],
                label_level=LabelLevelResult(
                    status="not_mentioned",
                    evidence=[],
                    negated_evidence=[],
                ),
            )
        return DataCategoryResult(detected_labels=detected_labels)
