import { afterEach, describe, expect, it, vi } from "vitest";
import {
  isLocalImageSource,
  localImageDataUrl,
  localImagePath,
  receiveLocalImage,
  requestLocalImage,
  resetLocalImages,
  subscribeLocalImages,
} from "./localImages";
import type { Outbound } from "./types";

afterEach(() => {
  resetLocalImages();
  window.__piNativePost = undefined;
});

describe("local images", () => {
  it("treats relative, absolute and drive paths as local but keeps web URLs untouched", () => {
    expect(isLocalImageSource("前进四·Blender版/图.png")).toBe(true);
    expect(isLocalImageSource("/tmp/a.png")).toBe(true);
    expect(isLocalImageSource("C:/Users/a.png")).toBe(true);
    expect(isLocalImageSource("https://example.com/a.png")).toBe(false);
    expect(isLocalImageSource("data:image/png;base64,AAAA")).toBe(false);
    expect(isLocalImageSource("blob:abc")).toBe(false);
    expect(isLocalImageSource("//cdn.example.com/a.png")).toBe(false);
    expect(isLocalImageSource("")).toBe(false);
  });

  it("decodes markdown-it percent encoding and keeps malformed input as is", () => {
    expect(localImagePath("%E5%89%8D%E8%BF%9B%E5%9B%9B/a%20b.png")).toBe("前进四/a b.png");
    expect(localImagePath("100%bad.png")).toBe("100%bad.png");
  });

  it("requests each path once and ignores failures on retry", () => {
    const sent: Outbound[] = [];
    window.__piNativePost = (message) => sent.push(message);

    requestLocalImage("图.png");
    requestLocalImage("图.png");
    expect(sent).toEqual([{ type: "load_image", path: "图.png" }]);

    receiveLocalImage("图.png", null, "image not found");
    requestLocalImage("图.png");
    expect(sent).toHaveLength(1);
    expect(localImageDataUrl("图.png")).toBeNull();
  });

  it("caches the host data uri and notifies subscribers", () => {
    const listener = vi.fn();
    const unsubscribe = subscribeLocalImages(listener);

    receiveLocalImage("图.png", "data:image/png;base64,AAAA", null);

    expect(localImageDataUrl("图.png")).toBe("data:image/png;base64,AAAA");
    expect(listener).toHaveBeenCalledTimes(1);

    receiveLocalImage("图.png", "data:image/png;base64,AAAA", null);
    expect(listener).toHaveBeenCalledTimes(1);

    unsubscribe();
    receiveLocalImage("图2.png", "data:image/png;base64,BBBB", null);
    expect(listener).toHaveBeenCalledTimes(1);
  });
});
