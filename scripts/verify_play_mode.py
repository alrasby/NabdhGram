"""Read the same Play demo setting for manifest generation and release checks."""
import os

PLAY_REVIEW = "net.nabdhserv.nabdhgram.PLAY_REVIEW"


def demo_enabled():
    value = os.environ.get("NABDH_PLAY_REVIEW_DEMO", "false")
    if value not in ("true", "false"):
        raise ValueError("NABDH_PLAY_REVIEW_DEMO must be true or false")
    return value == "true"
