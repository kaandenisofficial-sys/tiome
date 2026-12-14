import unittest
import numpy as np
from sface_engine import FaceInputError, SFaceEngine, compare_embeddings


class SFaceContractTests(unittest.TestCase):
    def setUp(self):
        self.a = np.zeros(128, dtype=np.float32)
        self.a[0] = 1
        self.b = np.zeros(128, dtype=np.float32)
        self.b[1] = 1

    def test_identical_embeddings_not_automatically_verified(self):
        result = compare_embeddings(self.a, self.a)
        self.assertAlmostEqual(result.cosine_similarity, 1)
        self.assertIsNone(result.threshold_passed)
        self.assertFalse(result.profile_verified)
        self.assertFalse(result.liveness_verified)

    def test_different_embeddings(self):
        result = compare_embeddings(self.a, self.b, 0.5)
        self.assertAlmostEqual(result.cosine_similarity, 0)
        self.assertFalse(result.threshold_passed)

    def test_threshold_does_not_assert_liveness_or_profile_verification(self):
        result = compare_embeddings(self.a, self.a, 0.5)
        self.assertTrue(result.threshold_passed)
        self.assertFalse(result.liveness_verified)
        self.assertFalse(result.profile_verified)

    def test_rescaling_feature_does_not_change_score(self):
        self.assertAlmostEqual(compare_embeddings(self.a * 30, self.a).cosine_similarity, 1)

    def test_swapping_inputs_does_not_change_score(self):
        self.assertEqual(compare_embeddings(self.a, self.b), compare_embeddings(self.b, self.a))

    def test_empty_or_invalid_features_rejected(self):
        for feature in ([], [1], np.zeros(128), np.full(128, np.nan), np.full(128, np.inf), np.zeros(127), np.zeros(129)):
            with self.subTest(length=np.asarray(feature).size):
                with self.assertRaises(FaceInputError):
                    compare_embeddings(feature, self.a)

    def test_invalid_thresholds_rejected(self):
        for threshold in (True, False, -1, 1, np.nan, np.inf, "0.5"):
            with self.subTest(threshold=str(threshold)):
                with self.assertRaises(FaceInputError):
                    compare_embeddings(self.a, self.a, threshold)

    def test_missing_model_not_silently_accepted(self):
        with self.assertRaises(RuntimeError):
            SFaceEngine(model_directory="missing-model-directory")


if __name__ == "__main__":
    unittest.main()
