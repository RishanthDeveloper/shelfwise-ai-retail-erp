import numpy as np
import pytest

torch = pytest.importorskip("torch")

from export_dqn_weights import export_state_dict_to_npz
from main import predict_dqn_numpy
from shelfwise_dqn_model import QNetwork


def test_numpy_dqn_matches_torch_on_random_states(tmp_path):
    torch.manual_seed(123)
    net = QNetwork(state_size=10, action_size=4)
    net.eval()

    npz_path = export_state_dict_to_npz(net.state_dict(), tmp_path / "dqn_weights.npz")
    with np.load(npz_path) as data:
        weights = {k: data[k] for k in data.files}

    rng = np.random.default_rng(42)
    states = rng.uniform(-2.0, 2.0, size=(32, 10)).astype(np.float32)

    with torch.no_grad():
        torch_out = net(torch.from_numpy(states)).numpy()

    numpy_out_batch = np.stack([predict_dqn_numpy(s, weights) for s in states])
    np.testing.assert_allclose(numpy_out_batch, torch_out, rtol=1e-5, atol=1e-5)
