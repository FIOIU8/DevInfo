import { DeviceInfoNative } from "devinfo-native";
import type { CoreSample, InfoItem, Metric } from "../model/types";

export interface NativePlatform {
  os: string;
  arch: string;
  version: string;
  host: string;
}

export interface NativeSnapshot {
  platform: NativePlatform;
  items: InfoItem[];
  metrics: Metric[];
}

export interface NativeLive {
  metrics: Metric[];
  cores: CoreSample[];
  history: number[];
  timestamp: number;
}

export function nativeCapabilities(): Record<string, unknown> {
  return JSON.parse(DeviceInfoNative.capabilities()) as Record<string, unknown>;
}

export async function nativeSnapshot(section = "all"): Promise<NativeSnapshot> {
  const json = await DeviceInfoNative.snapshot(section);
  return JSON.parse(json) as NativeSnapshot;
}

export async function nativeLive(): Promise<NativeLive> {
  const json = await DeviceInfoNative.live();
  return JSON.parse(json) as NativeLive;
}
