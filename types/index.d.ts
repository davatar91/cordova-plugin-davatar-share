export interface ShareFile {
  uri: string
  name?: string
  mimeType?: string
}

export interface ShareOptions {
  text?: string
  url?: string
  files?: ShareFile[]
  /** The button that opened the sheet, used to position the iPad popover. */
  anchor?: HTMLElement
}

export interface ShareResult {
  status: 'opened'
}

export interface ShareError extends Error {
  code: 'INVALID_ARGUMENT' | 'FILE_UNREADABLE' | 'BUSY' | 'UNAVAILABLE'
  /** Zero-based position in files, when an attachment caused the error. */
  index?: number
}

declare global {
  interface CordovaPlugins {
    davatarShare: {
      share(options: ShareOptions): Promise<ShareResult>
    }
  }
}
