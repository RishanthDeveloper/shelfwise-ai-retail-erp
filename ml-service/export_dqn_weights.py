"""
Export trained PyTorch DQN QNetwork weights to a pure NumPy .npz archive
so the production ML service can run inference without PyTorch.
"""

from __future__ import annotations
from pathlib import Path
import os
import numpy as np

LAYER_KEYS = [
    ("net.0.weight", "w0"),
    ("net.0.bias", "b0"),
    ("net.3.weight", "w3"),
    ("net.3.bias", "b3"),
    ("net.6.weight", "w6"),
    ("net.6.bias", "b6"),
    ("net.8.weight", "w8"),
    ("net.8.bias", "b8"),
]


def export_state_dict_to_npz(state_dict: dict, out_path: Path | str) -> Path:
    """Save QNetwork state_dict tensors as float32 NumPy arrays in an .npz file."""
    out_path = Path(out_path)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    arrays = {}
    for torch_key, np_key in LAYER_KEYS:
        tensor = state_dict[torch_key]
        if hasattr(tensor, "detach"):
            arr = tensor.detach().cpu().numpy().astype(np.float32)
        else:
            arr = np.asarray(tensor, dtype=np.float32)
        arrays[np_key] = arr
    np.savez(out_path, **arrays)
    return out_path


def main() -> None:
    import torch
    from shelfwise_dqn_model import QNetwork

    model_dir = Path(os.getenv("MODEL_DIR", "./models"))
    pth_path = model_dir / "dqn_model.pth"
    npz_path = model_dir / "dqn_weights.npz"

    if not pth_path.exists():
        raise FileNotFoundError(f"Trained PyTorch model not found at {pth_path}")

    net = QNetwork(state_size=10, action_size=4)
    state_dict = torch.load(str(pth_path), map_location="cpu", weights_only=True)
    net.load_state_dict(state_dict)
    net.eval()

    export_state_dict_to_npz(net.state_dict(), npz_path)
    print(f"Exported DQN weights to {npz_path}")


if __name__ == "__main__":
    main()
