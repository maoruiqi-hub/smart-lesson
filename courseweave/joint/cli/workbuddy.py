"""Compatibility entry point for previously installed local MCP configurations."""
from pathlib import Path
import runpy

if __name__ == "__main__":
    runpy.run_path(str(Path(__file__).with_name("agent.py")), run_name="__main__")
