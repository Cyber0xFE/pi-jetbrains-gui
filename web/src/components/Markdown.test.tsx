import { act, cleanup, fireEvent, render } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { closeOpenFence, escapeBackslashEscapes, fileReferenceFromLink, Markdown } from "./Markdown";
import { receiveLocalImage, resetLocalImages } from "../localImages";

afterEach(() => {
  cleanup();
  window.__piNativePost = undefined;
  resetLocalImages();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe("closeOpenFence", () => {
  it("leaves balanced fences untouched", () => {
    const text = "```ts\nconst a = 1;\n```";
    expect(closeOpenFence(text)).toBe(text);
  });

  it("closes an unterminated fence", () => {
    expect(closeOpenFence("text\n```ts\nconst a = 1;")).toBe("text\n```ts\nconst a = 1;\n```");
  });
});

describe("escapeBackslashEscapes", () => {
  it("doubles backslashes before ASCII punctuation", () => {
    expect(escapeBackslashEscapes("C:\\Users\\Bebop\\.pi\\agent")).toBe("C:\\Users\\Bebop\\\\.pi\\agent");
    expect(escapeBackslashEscapes("写 \\* 转义")).toBe("写 \\\\* 转义");
  });

  it("leaves backslashes before letters and digits untouched", () => {
    expect(escapeBackslashEscapes("\\Users\\Bebop2")).toBe("\\Users\\Bebop2");
  });
});

describe("Markdown", () => {
  it("renders user text backslashes literally instead of eating CommonMark escapes", () => {
    const source = "我刚才打开 @C:\\Users\\Bebop\\.pi\\agent\\models-store.json 怎么还有?";
    const { container } = render(<Markdown text={source} streaming={false} userText />);
    expect(container.textContent).toContain("Bebop\\.pi\\agent");
  });

  it("keeps assistant Markdown escape semantics by default", () => {
    const { container } = render(<Markdown text={"C:\\Users\\Bebop\\.pi"} streaming={false} />);
    expect(container.textContent).toContain("Bebop.pi");
  });

  it("keeps file paths inside inline code as code", () => {
    const source = "你指向的 `api/app/agents/specialists.py:154-232` 是 **`QualityReviewAgent`（质量审查 Agent）**。";
    const { container } = render(
      <Markdown text={source} streaming={false} fileReferences={["api/app/agents/specialists.py"]} />,
    );
    expect(container.querySelector(".md-file-reference")).toBeNull();
    expect(container.querySelectorAll("code")).toHaveLength(2);
    expect(container.querySelector("strong")?.textContent).toBe("QualityReviewAgent（质量审查 Agent）");
  });

  it("keeps ordinary inline code containing an operator untouched", () => {
    const source = "Use `a ** b` in the expression.";
    const { container } = render(<Markdown text={source} streaming={false} />);
    expect(container.querySelector("code")?.textContent).toBe("a ** b");
  });

  it("parses line numbers from local file links", () => {
    expect(fileReferenceFromLink("api/app/services/agent_runs.py:499")).toEqual({
      path: "api/app/services/agent_runs.py",
      line: 499,
    });
    expect(fileReferenceFromLink("src/main.kt:12-14")).toEqual({
      path: "src/main.kt",
      line: 12,
      endLine: 14,
    });
    expect(fileReferenceFromLink("src/main.kt#L12")).toEqual({ path: "src/main.kt", line: 12 });
    expect(fileReferenceFromLink("C:/src/main.kt:12")).toEqual({ path: "C:/src/main.kt", line: 12 });
    expect(fileReferenceFromLink("src/main.kt:12", "src/main.kt:12-14")).toEqual({
      path: "src/main.kt",
      line: 12,
      endLine: 14,
    });
  });

  it("renders paragraphs, code and lists", () => {
    const { container } = render(<Markdown text={"hello **world**\n\n- one\n- two"} streaming={false} />);
    expect(container.querySelector("strong")?.textContent).toBe("world");
    expect(container.querySelectorAll("li")).toHaveLength(2);
  });

  it("renders emphasis whose closing marker is followed by CJK text", () => {
    // CommonMark leaves `**…（…）**一起` literal because the closer is preceded by fullwidth
    // punctuation; the CJK-friendly rule renders it as bold instead.
    const source = "会把**截至此刻的完整状态（含 payload）**一起写进 Postgres。";
    const { container } = render(<Markdown text={source} streaming={false} />);
    expect(container.querySelector("strong")?.textContent).toBe("截至此刻的完整状态（含 payload）");
  });

  it("keeps a bold marker that follows a bare URL directly by CJK text", () => {
    // linkify runs before emphasis and used to swallow the closing `**` plus the CJK tail into
    // the link, leaving `**` literal and the bold unclosed.
    const source =
      "**打开：http://localhost:3000/stores/5**（店铺 5 = 天猫小家电旗舰店，库存 5 / 预警线 8，属于低库存）";
    const { container } = render(<Markdown text={source} streaming={false} />);
    const anchor = container.querySelector("a");
    expect(container.querySelector("strong")?.textContent).toBe("打开：http://localhost:3000/stores/5");
    expect(anchor?.textContent).toBe("http://localhost:3000/stores/5");
    expect(anchor?.getAttribute("href")).toBe("http://localhost:3000/stores/5");
    expect(container.textContent).not.toContain("**");
    expect(container.textContent).toContain("（店铺 5 = 天猫小家电旗舰店");
  });

  it("keeps full-width punctuation that follows a bare URL out of the link target", () => {
    // linkify-it's path character class only excludes ASCII punctuation, so `）` used to end up
    // in the anchor text and href (`http://localhost:3000/login%EF%BC%89`).
    const source = "1. 点右上角 「登录」按钮（或直接访问 http://localhost:3000/login）";
    const { container } = render(<Markdown text={source} streaming={false} />);
    const anchor = container.querySelector("a");
    expect(anchor?.textContent).toBe("http://localhost:3000/login");
    expect(anchor?.getAttribute("href")).toBe("http://localhost:3000/login");
    expect(container.textContent).toContain("http://localhost:3000/login）");
  });

  it("trims trailing CJK punctuation runs from a bare URL", () => {
    const { container } = render(<Markdown text={"详见 http://localhost:3000/login）。"} streaming={false} />);
    const anchor = container.querySelector("a");
    expect(anchor?.textContent).toBe("http://localhost:3000/login");
    expect(container.textContent).toContain("login）。");
  });

  it("stops a bare URL where full-width punctuation starts, not only at its tail", () => {
    // linkify-it matched through `（Latest，非` and encoded it into the href, so the tail-only
    // trim could not help: the URL ended with `非`, which is not punctuation.
    const source =
      "地址：https://github.com/Cyber0xFE/pi-jetbrains-gui/releases/tag/v0.6.0（Latest，非 draft / 非 prerelease）";
    const { container } = render(<Markdown text={source} streaming={false} />);
    const anchor = container.querySelector("a");
    expect(anchor?.textContent).toBe("https://github.com/Cyber0xFE/pi-jetbrains-gui/releases/tag/v0.6.0");
    expect(anchor?.getAttribute("href")).toBe("https://github.com/Cyber0xFE/pi-jetbrains-gui/releases/tag/v0.6.0");
    expect(container.textContent).toContain("v0.6.0（Latest，非 draft / 非 prerelease）");
  });

  it("stops a bare URL at a full-width comma inside the sentence", () => {
    const { container } = render(<Markdown text={"见 https://pi.dev/docs，那里有更多示例"} streaming={false} />);
    const anchor = container.querySelector("a");
    expect(anchor?.textContent).toBe("https://pi.dev/docs");
    expect(anchor?.getAttribute("href")).toBe("https://pi.dev/docs");
    expect(container.textContent).toContain("https://pi.dev/docs，那里有更多示例");
  });

  it("keeps intraword underscores literal while rendering CJK-adjacent emphasis", () => {
    const { container } = render(<Markdown text={"foo_bar_baz 与 **中文**一起"} streaming={false} />);
    expect(container.querySelector("strong")?.textContent).toBe("中文");
    expect(container.textContent).toContain("foo_bar_baz");
  });

  it("highlights fenced code once the message is complete", () => {
    const { container } = render(
      <Markdown text={"```ts\nconst answer: number = 42;\n```"} streaming={false} />,
    );
    expect(container.querySelector("pre code .hljs-keyword")).not.toBeNull();
    expect(container.querySelector(".markdown-card-copy")).not.toBeNull();
  });

  it("keeps a still-open fence inside the code block while streaming", () => {
    const { container } = render(<Markdown text={"before\n```ts\nconst a = 1;"} streaming={true} />);
    expect(container.querySelector("pre code")?.textContent).toContain("const a = 1;");
  });

  it("copies code when clicking the icon and restores it after success feedback", async () => {
    vi.useFakeTimers();
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal("navigator", Object.create(navigator, { clipboard: { value: { writeText } } }));
    const view = render(<Markdown text={"```\nMySQL 业务库\n```"} streaming={false} />);
    const button = view.getByRole("button", { name: "复制代码块" });
    expect(button.textContent).toBe("");
    const icon = button.querySelector("svg")!;
    const original = icon.outerHTML;

    await act(async () => { fireEvent.click(icon.querySelector("path")!); });
    expect(writeText).toHaveBeenCalledWith("MySQL 业务库\n");
    expect(view.getByRole("button", { name: "已复制" }).title).toBe("已复制");
    expect(button.textContent).toBe("");
    expect(button.querySelector("svg")?.outerHTML).not.toBe(original);

    act(() => { vi.advanceTimersByTime(1200); });
    expect(view.getByRole("button", { name: "复制代码块" }).title).toBe("复制代码块");
    expect(button.querySelector("svg")?.outerHTML).toBe(original);
  });

  it("never lets raw HTML through", () => {
    const { container } = render(<Markdown text={'<img src=x onerror="alert(1)">'} streaming={false} />);
    expect(container.querySelector("img")).toBeNull();
  });

  it("opens relative Markdown file links in the IDE", () => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(
      <Markdown text={'[agent-graph.drawio](agent-graph.drawio)'} streaming={false} />,
    );

    fireEvent.click(view.getByRole("link", { name: "agent-graph.drawio" }));

    expect(sent).toEqual([{ type: "open_path", path: "agent-graph.drawio" }]);
  });

  it("opens Markdown file links at their referenced line", () => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(
      <Markdown text={'[api/app/services/agent_runs.py:499](api/app/services/agent_runs.py:499)'} streaming={false} />,
    );

    fireEvent.click(view.getByRole("link", { name: "api/app/services/agent_runs.py:499" }));

    expect(sent).toEqual([{ type: "open_path", path: "api/app/services/agent_runs.py", line: 499 }]);
  });

  it("selects a referenced line range from Markdown file links", () => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(
      <Markdown text={'[api/app/agents/contracts.py:20-31](api/app/agents/contracts.py:20-31)'} streaming={false} />,
    );

    fireEvent.click(view.getByRole("link", { name: "api/app/agents/contracts.py:20-31" }));

    expect(sent).toEqual([{
      type: "open_path",
      path: "api/app/agents/contracts.py",
      line: 20,
      endLine: 31,
    }]);
  });

  it.each([
    { href: "api/app/agents/contracts.py:20", path: "api/app/agents/contracts.py" },
    {
      href: "D:/workspace/ecommerce_operation_assistant/api/app/agents/contracts.py#L20",
      path: "D:/workspace/ecommerce_operation_assistant/api/app/agents/contracts.py",
    },
  ])("keeps the label range when href has only a start line: $href", ({ href, path }) => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(
      <Markdown text={`[api/app/agents/contracts.py:20-31](${href})`} streaming={false} />,
    );

    fireEvent.click(view.getByRole("link", { name: "api/app/agents/contracts.py:20-31" }));

    expect(sent).toEqual([{
      type: "open_path",
      path,
      line: 20,
      endLine: 31,
    }]);
  });

  it("keeps web links opening in the external browser", () => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(<Markdown text={'[draw.io](https://draw.io)'} streaming={false} />);

    fireEvent.click(view.getByRole("link", { name: "draw.io" }));

    expect(sent).toEqual([{ type: "open_url", url: "https://draw.io" }]);
  });
});

describe("Markdown local images", () => {
  it("asks the host to load a relative image and fills in the data uri", () => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(
      <Markdown text={"![直筒喷管](前进四·Blender版/单管.png)"} streaming={false} />,
    );

    const image = view.container.querySelector<HTMLImageElement>("img")!;
    expect(image.dataset.localImage).toBe("前进四·Blender版/单管.png");
    expect(image.getAttribute("src")).toBeNull();
    expect(sent).toEqual([{ type: "load_image", path: "前进四·Blender版/单管.png" }]);

    act(() => receiveLocalImage("前进四·Blender版/单管.png", "data:image/png;base64,AAAA", null));
    expect(image.getAttribute("src")).toBe("data:image/png;base64,AAAA");
  });

  it("leaves remote image URLs to Chromium", () => {
    const sent: unknown[] = [];
    window.__piNativePost = (message) => sent.push(message);
    const view = render(<Markdown text={"![remote](https://example.com/a.png)"} streaming={false} />);

    const image = view.container.querySelector<HTMLImageElement>("img")!;
    expect(image.getAttribute("src")).toBe("https://example.com/a.png");
    expect(image.dataset.localImage).toBeUndefined();
    expect(sent).toEqual([]);
  });
});

describe("Markdown search highlighting", () => {
  const highlight = (text: string) => {
    const matches: Array<{ start: number; end: number }> = [];
    const lower = text.toLowerCase();
    let index = lower.indexOf("build");
    while (index !== -1) {
      matches.push({ start: index, end: index + 5 });
      index = lower.indexOf("build", index + 5);
    }
    return matches;
  };

  it("wraps matches in plain text with mark.search-hit", () => {
    const { container } = render(<Markdown text="重新 build 一下" streaming={false} searchHighlight={highlight} />);
    const mark = container.querySelector("mark.search-hit");
    expect(mark?.textContent).toBe("build");
    expect(container.textContent).toContain("重新 build 一下");
  });

  it("wraps matches inside inline code as well", () => {
    const { container } = render(<Markdown text="运行 `npm run build`" streaming={false} searchHighlight={highlight} />);
    expect(container.querySelector("code mark.search-hit")?.textContent).toBe("build");
  });

  it("keeps HTML escaping intact around highlighted runs", () => {
    const { container } = render(<Markdown text="a <b> build" streaming={false} searchHighlight={highlight} />);
    expect(container.innerHTML).not.toContain("<b> ");
    expect(container.querySelector("mark.search-hit")?.textContent).toBe("build");
  });

  it("renders without marks when the highlighter matches nothing", () => {
    const { container } = render(<Markdown text="nothing here" streaming={false} searchHighlight={highlight} />);
    expect(container.querySelector("mark.search-hit")).toBeNull();
  });
});
