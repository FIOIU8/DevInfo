import { locale, network, pixelRatio, platform, windowSize } from "nsh";
import { available, type Field, type InfoItem, unavailable, unsupported } from "../model/types";

/**
 * The web stand-in for the Rust collector. nsh resolves this file only on
 * targets where the `devinfo-native` nshm is not linked, so the desktop and
 * mobile builds keep the native module.
 */

interface ConnectionLike {
  effectiveType?: string;
  downlink?: number;
  rtt?: number;
}

interface NavigatorLike {
  userAgent?: string;
  hardwareConcurrency?: number;
  deviceMemory?: number;
  connection?: ConnectionLike;
}

interface ScreenLike {
  width?: number;
  height?: number;
  colorDepth?: number;
}

const navigatorLike = (): NavigatorLike | undefined =>
  (globalThis as unknown as { navigator?: NavigatorLike }).navigator;

const screenLike = (): ScreenLike | undefined =>
  (globalThis as unknown as { screen?: ScreenLike }).screen;

function browserField(): Field<string> {
  const value = navigatorLike()?.userAgent;
  return value ? available(value) : unavailable("The browser does not expose it");
}

function coreField(): Field<string> {
  const value = navigatorLike()?.hardwareConcurrency;
  return value ? available(String(value)) : unavailable("The browser does not expose it");
}

function memoryField(): Field<string> {
  const value = navigatorLike()?.deviceMemory;
  return value ? available(`${value} GB`) : unavailable("The browser does not expose it");
}

function connectionField(): Field<string> {
  const connection = navigatorLike()?.connection;
  if (!connection) return unavailable("The browser does not expose it");
  const parts = [connection.effectiveType, connection.downlink === undefined ? undefined : `${connection.downlink} Mbps`, connection.rtt === undefined ? undefined : `${connection.rtt} ms`];
  const detail = parts.filter((part): part is string => Boolean(part)).join(" · ");
  return detail ? available(detail) : unavailable("The browser does not expose it");
}

function screenField(): Field<string> {
  const screen = screenLike();
  if (!screen?.width || !screen.height) return unavailable("The browser does not expose it");
  const depth = screen.colorDepth ? ` · ${screen.colorDepth}-bit` : "";
  return available(`${screen.width} × ${screen.height}${depth}`);
}

function networkField(): Field<string> {
  const state = network();
  if (!state.online) return available("offline");
  return available(state.kind === "unknown" ? "online" : state.kind);
}

function items(): InfoItem[] {
  const size = windowSize();
  return [
    { id: "browser", section: "device", label: "Browser", value: browserField() },
    { id: "platform", section: "device", label: "Platform", value: available(`${platform.os} ${platform.version}`) },
    { id: "locale", section: "device", label: "Locale", value: available(locale()) },
    { id: "identifiers", section: "identifiers", label: "Identifiers", value: unsupported("web") },
    { id: "window", section: "display", label: "Window", value: available(`${Math.round(size.width)} × ${Math.round(size.height)} pt`) },
    { id: "screen", section: "display", label: "Screen", value: screenField() },
    { id: "ratio", section: "display", label: "Pixel ratio", value: available(pixelRatio().toFixed(2)) },
    { id: "cores", section: "soc", label: "Logical cores", value: coreField() },
    { id: "memory", section: "soc", label: "Device memory", value: memoryField() },
    { id: "network", section: "power", label: "Network", value: networkField() },
    { id: "connection", section: "power", label: "Connection", value: connectionField() },
    { id: "battery", section: "power", label: "Battery", value: unsupported("web") },
    { id: "camera", section: "camera", label: "Camera", value: unavailable("Not collected in the web build yet") },
    { id: "sensors", section: "sensors", label: "Sensors", value: unsupported("web") },
    { id: "apps", section: "apps", label: "Runtime", value: available("Native Shell 0.8.1") },
  ];
}

export const DeviceInfoNative = {
  capabilities(): string {
    return JSON.stringify({
      version: "0.1.0",
      platform: "web",
      arch: "wasm",
      sections: ["device", "identifiers", "display", "soc", "power", "camera", "sensors", "apps"],
      live: false,
      native: false,
    });
  },

  async snapshot(section: string): Promise<string> {
    const all = items();
    const filtered = section === "all" ? all : all.filter((item) => item.section === section);
    return JSON.stringify({
      platform: { os: "web", arch: "wasm", version: platform.version, host: "browser" },
      items: filtered,
      metrics: [],
    });
  },

  async live(): Promise<string> {
    return JSON.stringify({ metrics: [], cores: [], history: [], timestamp: Date.now() });
  },
};
