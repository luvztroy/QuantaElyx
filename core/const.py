__version__ = "1.1.0"
__id__ = "quanta"
__build__ = "2739"
dex = "2637"
buildChannel = "dev"
closed = False
lifecycleGeneration = 0


def beginLifecycle():
    global closed, lifecycleGeneration
    lifecycleGeneration += 1
    closed = False
    return lifecycleGeneration


def endLifecycle():
    global closed, lifecycleGeneration
    lifecycleGeneration += 1
    closed = True
    return lifecycleGeneration


def lifecycleCurrent(generation):
    return not closed and generation == lifecycleGeneration

configEndpoint = "aHR0cHM6Ly9xdWFudGFmbGFncy5xdWFudGEtc3RhdHMud29ya2Vycy5kZXYvYXBpL3YxL2NvbmZpZw=="
bugReportEndpoint = "aHR0cHM6Ly9xdWFudGFmbGFncy5xdWFudGEtc3RhdHMud29ya2Vycy5kZXYvYXBpL3YxL2J1Z3M="
