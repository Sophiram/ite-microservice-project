import time
from collections import deque
from threading import Lock


class RequestLimiter:

    def __init__(self, limit: int = 100):
        self.limit = limit
        self.requests = deque()
        self.lock = Lock()

    def allow(self) -> bool:
        now = time.monotonic()

        with self.lock:
            while self.requests and now - self.requests[0] >= 86400:
                self.requests.popleft()

            if len(self.requests) >= self.limit:
                return False

            self.requests.append(now)
            return True