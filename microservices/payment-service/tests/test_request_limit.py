import unittest

from unittest.mock import patch
from utils.request_limit import RequestLimiter


class TestRequestLimiter(unittest.TestCase):

    def test_request_limit(self):
        limiter = RequestLimiter(limit=2)

        self.assertTrue(limiter.allow())
        self.assertTrue(limiter.allow())
        self.assertFalse(limiter.allow())

    @patch("utils.request_limit.time.monotonic")
    def test_limit_expiration(self, mock_time):
        mock_time.side_effect = [0, 1, 86400]

        limiter = RequestLimiter(limit=2)

        self.assertTrue(limiter.allow())
        self.assertTrue(limiter.allow())
        self.assertTrue(limiter.allow())