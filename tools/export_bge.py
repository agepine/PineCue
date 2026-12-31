"""Export BAAI's original FP32 BERT to ONNX. Only ever load local safetensors."""
from pathlib import Path
import os

os.environ["HF_HUB_OFFLINE"] = "1"
os.environ["TRANSFORMERS_OFFLINE"] = "1"


def export(source: Path, target: Path, vocab: Path):
    import numpy as np
    import onnx
    import onnxruntime as ort
    import torch
    from transformers import BertModel, BertTokenizer

    torch.set_num_threads(1)
    model, details = BertModel.from_pretrained(
        str(source), local_files_only=True, use_safetensors=True, attn_implementation="eager",
        output_loading_info=True)
    if any(details.get(k) for k in ("missing_keys", "unexpected_keys", "mismatched_keys", "error_msgs")):
        raise ValueError(str(details))
    model.eval()

    class Encoder(torch.nn.Module):
        def __init__(self, bert):
            super().__init__()
            self.bert = bert

        def forward(self, input_ids, attention_mask, token_type_ids):
            # PineCue consumes the final CLS vector and normalizes on device.
            return self.bert(input_ids, attention_mask, token_type_ids, return_dict=False)[0][:, 0, :]

    encoder = Encoder(model).eval()
    tokenizer = BertTokenizer(vocab_file=str(vocab), do_lower_case=True)
    names = ["input_ids", "attention_mask", "token_type_ids"]

    def inputs(text):
        batch = tokenizer(text, max_length=64, truncation=True, return_tensors="pt")
        return tuple(batch[name] for name in names)

    with torch.no_grad():
        torch.onnx.export(encoder, inputs("青松提词"), str(target), input_names=names,
                          output_names=["cls"], dynamic_axes={k: {1: "sequence"} for k in names},
                          opset_version=17, dynamo=False)
        onnx.checker.check_model(str(target))
        options = ort.SessionOptions()
        options.intra_op_num_threads = 1
        session = ort.InferenceSession(str(target), options, providers=["CPUExecutionProvider"])
        worst = 0.0
        for text in ("", "好", "口播时可以临时换句话说", "说到哪里就跟到哪里", "PineCue 离线提词",
                     "Pause and resume.", "录音测试" * 20):
            args = inputs(text)
            reference = encoder(*args).numpy()
            output, = session.run(None, dict(zip(names, (x.numpy() for x in args))))
            if output.shape != (1, 512) or output.dtype != np.float32 or not np.isfinite(output).all():
                raise ValueError("Invalid BGE CLS embedding")
            np.testing.assert_allclose(output, reference, rtol=1e-4, atol=2e-5)
            worst = max(worst, float(np.abs(output - reference).max()))
        print("BGE FP32: 7/7 reference checks passed, max absolute error", worst)
