# TRIVEX semantic intent assets

Model: `intfloat/multilingual-e5-small`, MIT license, revision
`614241f622f53c4eeff9890bdc4f31cfecc418b3`.
Pinned generic INT8 ONNX export: `Xenova/multilingual-e5-small`, revision
`761b726dd34fb83930e26aab4e9ac3899aa1fa78`, `onnx/model_quantized.onnx`.

Sources:
- https://huggingface.co/intfloat/multilingual-e5-small
- https://huggingface.co/Xenova/multilingual-e5-small
- https://onnxruntime.ai/docs/extensions/

The model covers the XLM-R 100-language set, including en/hi/kn/mr/te;
coverage is not a promise of equal language accuracy.
Tokenizer: the upstream SentencePiece model, converted with the official
ONNX Extensions XLMRobertaTokenizer converter (BOS/EOS + fairseq ID mapping).
`tokenizer.onnx` embeds the original SentencePiece bytes. Reference tokenizer
files are retained under `work/semantic-prep`; preparation downloads pinned files.
Inputs use `query: ` even for non-English sentences. Runtime takes the attention
mask mean of token embeddings and L2-normalizes. Inputs over 128 tokens are
rejected rather than silently truncated. Reference centroids are precomputed,
one per intent/language; the highest language-centroid cosine represents each intent.

Reproduce with `tools/semantic-requirements.txt` in the workspace Python environment,
then `python tools/prepare_semantic_model.py`. The preparation tool validates exact
reference token IDs, embedding shape/norm, and calibrates score/margin thresholds
against the development set. `outputs/semantic-validation.json` records scores,
false rejects, size and host timing. This is calibration, not an independent accuracy
benchmark. Four supplied positive cases are currently conservatively rejected.

Only CAMERA, READING, SHOW_LOCATION, SETTINGS, GUIDE, BACK_HOME may be returned.
Exact fixed commands bypass the model. No calls, SMS, SOS, Emergency, or contact
changes can be created by semantic output. No conversational memory or cloud LLM.

English: Vosk remains primary. A sufficiently nonempty unknown final result outside
TTS/phone input can release Vosk and request an English Android recognition retry.
The original utterance is not buffered/replayed: the user must repeat it after the
prompt. Noise/lone unknowns are ignored. Vosk is restored on result/error/timeout.
Native recognition prefers the installed on-device service and falls back to the
existing default service on unsupported language; that service may need internet.
Semantic inference itself is always local.
