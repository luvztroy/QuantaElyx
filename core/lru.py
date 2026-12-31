import threading
from collections import OrderedDict


class SyncLRU:
    def __init__(self, maxSize):
        self.data = OrderedDict()
        self.maxSize = maxSize
        self.lock = threading.Lock()

    def get(self, key, default=None):
        with self.lock:
            try:
                value = self.data[key]
            except KeyError:
                return default
            self.data.move_to_end(key)
            return value

    def __setitem__(self, key, value):
        with self.lock:
            self.data[key] = value
            self.data.move_to_end(key)
            while len(self.data) > self.maxSize:
                self.data.popitem(last=False)

    def clear(self):
        with self.lock:
            self.data.clear()
