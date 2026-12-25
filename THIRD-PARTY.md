# Free software used in Comic Translator

The downloadable app contains the parts below. Thank you to everyone who made them.

| Part | Made by | Licence | Source |
|---|---|---|---|
| Java 21 (Eclipse Temurin) | OpenJDK and Eclipse Adoptium | GPL 2 with Classpath Exception | https://github.com/adoptium/jdk21u |
| JavaFX 21 | OpenJFX | GPL 2 with Classpath Exception | https://github.com/openjdk/jfx21u |
| ONNX Runtime | Microsoft | MIT | https://github.com/microsoft/onnxruntime |
| Ollama, with llama.cpp and ggml | Ollama and the ggml authors | MIT | https://github.com/ollama/ollama |
| PP-OCRv6 text-reading models | PaddlePaddle | Apache 2.0 | https://huggingface.co/PaddlePaddle |
| Apache PDFBox and Commons Logging | The Apache Software Foundation | Apache 2.0 | https://pdfbox.apache.org |
| SQLite JDBC | Taro L. Saito and contributors | Apache 2.0 | https://github.com/xerial/sqlite-jdbc |
| Gson and Error Prone annotations | Google | Apache 2.0 | https://github.com/google/gson |
| TwelveMonkeys ImageIO | Harald Kuhr | BSD 3-Clause | https://github.com/haraldk/TwelveMonkeys |

The translator, Qwen 3.5 by Alibaba Cloud (Apache 2.0), isn't in the app. It is downloaded from Ollama's library the first
time the app is opened.

Java's licence texts are inside the app, in `Contents/runtime/Contents/Home/legal`. Those of Ollama's parts are in
`Contents/app/ollama`. The Apache 2.0 licence is at https://www.apache.org/licenses/LICENSE-2.0, and GPL 2 with the
Classpath Exception is at https://openjdk.org/legal/gplv2+ce.html.

## MIT licence

Copyright (c) Ollama. Copyright (c) Microsoft Corporation.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation
files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy,
modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE,
ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## BSD 3-Clause licence (TwelveMonkeys ImageIO)

Copyright (c) Harald Kuhr. All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following
conditions are met:

- Redistributions of source code must retain the above copyright notice, this list of conditions and the following
  disclaimer.
- Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following
  disclaimer in the documentation and/or other materials provided with the distribution.
- Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products
  derived from this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF
USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT
LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED
OF THE POSSIBILITY OF SUCH DAMAGE.
