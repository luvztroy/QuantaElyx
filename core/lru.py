import threading
from collections import OrderedDict

lock = threading.RLock()


class SyncLRU:
    def __init__(self, maxSize):
        self.data = OrderedDict()
        self.maxSize = maxSize

    def get(self, key, default=None):
        with lock:
            try:
                value = self.data[key]
            except KeyError:
                return default
            self.data.move_to_end(key)
            return value

    def __setitem__(self, key, value):
        with lock:
            if key in self.data:
                self.data.move_to_end(key)
            self.data[key] = value
            while len(self.data) > self.maxSize:
                self.data.popitem(last=False)

    def clear(self):
        with lock:
            self.data.clear()
