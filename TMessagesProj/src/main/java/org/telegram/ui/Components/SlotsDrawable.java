package org.telegram.ui.Components;

import android.graphics.Bitmap;
import android.text.TextUtils;

import androidx.annotation.WorkerThread;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Cells.ChatMessageCell;

import java.io.File;

public final class SlotsDrawable extends RLottieDiceDrawable {

    private enum ReelValue {
        bar,
        berries,
        lemon,
        seven,
        sevenWin
    }

    private ReelValue left;
    private ReelValue center;
    private ReelValue right;

    private Bitmap backgroundBitmapTmp;
    private final RLottieNative[] lottieNatives = new RLottieNative[5];
    private final int[] frameCounts = new int[5];
    private final int[] frameNums = new int[5];

    private final RLottieNative[] secondLottieNatives = new RLottieNative[3];
    private final int[] secondFrameCounts = new int[3];
    private final int[] secondFrameNums = new int[3];

    private boolean playWinAnimation;
    private boolean invalidBase;
    private boolean invalidResult;

    public SlotsDrawable(String diceEmoji, int w, int h) {
        super(diceEmoji, w, h);
    }

    @Override
    @WorkerThread
    protected int beforeLoadFrameImpl() {
        if (isRecycled) {
            return LOAD_FRAME_RESULT_RECYCLED;
        }
        if (nativePtr == null || isDice == 2 && secondNativePtr == null) {
            return LOAD_FRAME_RESULT_ERROR;
        }
        if (isDice == 1) {
            for (RLottieNative animation : lottieNatives) {
                if (animation == null) {
                    return LOAD_FRAME_RESULT_ERROR;
                }
            }
        } else if (isDice == 2) {
            if (lottieNatives[0] == null || lottieNatives[4] == null) {
                return LOAD_FRAME_RESULT_ERROR;
            }
            for (RLottieNative animation : secondLottieNatives) {
                if (animation == null) {
                    return LOAD_FRAME_RESULT_ERROR;
                }
            }
        }
        return LOAD_FRAME_RESULT_OK;
    }

    @Override
    @WorkerThread
    protected int loadFrameRunnableImpl(Bitmap bitmap, boolean needClearBitmap) {
        if (backgroundBitmapTmp == null) {
            try {
                backgroundBitmapTmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            } catch (Throwable e) {
                FileLog.e(e);
                return LOAD_FRAME_RESULT_ERROR;
            }
        }


        int result;
        if (isDice == 1) {
            result = -1;
            for (int a = 0; a < lottieNatives.length; a++) {
                result = lottieNatives[a].getFrame(frameNums[a], backgroundBitmapTmp, a == 0);
                if (a == 0) {
                    continue;
                }
                if (frameNums[a] + 1 < frameCounts[a]) {
                    frameNums[a]++;
                } else if (a != 4) {
                    frameNums[a] = 0;
                    nextFrameIsLast = false;
                    if (secondNativePtr != null) {
                        isDice = 2;
                    }
                }
            }
        } else {
            if (setLastFrame) {
                for (int a = 0; a < secondFrameNums.length; a++) {
                    secondFrameNums[a] = secondFrameCounts[a] - 1;
                }
            }
            if (playWinAnimation) {
                if (frameNums[0] + 1 < frameCounts[0]) {
                    frameNums[0]++;
                } else {
                    frameNums[0] = -1;
                }
            }

            lottieNatives[0].getFrame(Math.max(frameNums[0], 0), backgroundBitmapTmp, true);
            for (int a = 0; a < secondLottieNatives.length; a++) {
                secondLottieNatives[a].getFrame(secondFrameNums[a] >= 0 ? secondFrameNums[a] : (secondFrameCounts[a] - 1), backgroundBitmapTmp, false);
                if (!nextFrameIsLast) {
                    if (secondFrameNums[a] + 1 < secondFrameCounts[a]) {
                        secondFrameNums[a]++;
                    } else {
                        secondFrameNums[a] = -1;
                    }
                }
            }
            result = lottieNatives[4].getFrame(frameNums[4], backgroundBitmapTmp, false);
            if (frameNums[4] + 1 < frameCounts[4]) {
                frameNums[4]++;
            }
            if (secondFrameNums[0] == -1 && secondFrameNums[1] == -1 && secondFrameNums[2] == -1) {
                nextFrameIsLast = true;
                autoRepeatPlayCount++;
            }
            if (left == right && right == center) {
                if (secondFrameNums[0] == secondFrameCounts[0] - 100) {
                    playWinAnimation = true;
                    if (left == ReelValue.sevenWin) {
                        Runnable runnable = onFinishCallback == null ? null : onFinishCallback.get();
                        if (runnable != null) {
                            AndroidUtilities.runOnUIThread(runnable);
                        }
                    }
                }
            } else {
                frameNums[0] = -1;
            }
        }
        if (result < 0) {
            return LOAD_FRAME_RESULT_ERROR;
        }
        Utilities.copyBitmaps(backgroundBitmapTmp, bitmap);
        return LOAD_FRAME_RESULT_OK;
    }

    @Override
    @WorkerThread
    protected void afterLoadFrameImpl() {

    }

    private ReelValue reelValue(int rawValue) {
        switch (rawValue) {
            case 0:
                return ReelValue.bar;
            case 1:
                return ReelValue.berries;
            case 2:
                return ReelValue.lemon;
            case 3:
            default:
                return ReelValue.seven;
        }
    }

    private void init(int rawValue) {
        rawValue--;

        int leftRawValue = rawValue & 3;
        int centerRawValue = rawValue >> 2 & 3;
        int rightRawValue = rawValue >> 4;

        ReelValue leftReelValue = reelValue(leftRawValue);
        ReelValue centerReelValue = reelValue(centerRawValue);
        ReelValue rightReelValue = reelValue(rightRawValue);

        if (leftReelValue == ReelValue.seven && centerReelValue == ReelValue.seven && rightReelValue == ReelValue.seven) {
            leftReelValue = ReelValue.sevenWin;
            centerReelValue = ReelValue.sevenWin;
            rightReelValue = ReelValue.sevenWin;
        }

        left = leftReelValue;
        center = centerReelValue;
        right = rightReelValue;
    }

    private boolean is777() {
        return left == ReelValue.sevenWin && center == ReelValue.sevenWin && right == ReelValue.sevenWin;
    }

    private void finishReadingLayer(ChatMessageCell cell, MessageObject message,
                                    TLRPC.TL_messages_stickerSet set, TLRPC.Document missing, boolean result) {
        AndroidUtilities.runOnUIThread(() -> {
            if (result) {
                secondLoadingInBackground = false;
            } else {
                loadingInBackground = false;
            }
            if (destroyAfterLoading) {
                recycle(true);
            } else if (missing == null) {
                if (result) {
                    invalidResult = true;
                } else {
                    invalidBase = true;
                }
                if (cell.getMessageObject() == message) {
                    cell.showDiceResultFallback(this);
                }
            } else if (cell.getMessageObject() == message) {
                int account = message.currentAccount;
                DownloadController.getInstance(account).addLoadingFileObserver(FileLoader.getAttachFileName(missing), message, cell);
                FileLoader.getInstance(account).loadFile(missing, set, FileLoader.PRIORITY_NORMAL, 1);
            }
        });
    }

    public boolean setBaseDice(ChatMessageCell messageCell, TLRPC.TL_messages_stickerSet stickerSet) {
        if (invalidBase || stickerSet.documents.size() < 21) {
            return false;
        }
        if (nativePtr != null || loadingInBackground) {
            return true;
        }
        loadingInBackground = true;
        MessageObject currentMessageObject = messageCell.getMessageObject();
        int account = messageCell.getMessageObject().currentAccount;
        Utilities.globalQueue.postRunnable(() -> {
            if (destroyAfterLoading) {
                AndroidUtilities.runOnUIThread(() -> {
                    loadingInBackground = false;
                    if (!secondLoadingInBackground && destroyAfterLoading) {
                        recycle(true);
                    }
                });
                return;
            }
            for (int a = 0; a < lottieNatives.length; a++) {
                if (lottieNatives[a] != null) {
                    continue;
                }
                int num;
                if (a == 0) {
                    num = 1;
                } else if (a == 1) {
                    num = 8;
                } else if (a == 2) {
                    num = 14;
                } else if (a == 3) {
                    num = 20;
                } else {
                    num = 2;
                }
                TLRPC.Document document = stickerSet.documents.get(num);
                File path = FileLoader.getInstance(account).getPathToAttach(document, true);
                String json = AndroidUtilities.readRes(path, 0);
                if (TextUtils.isEmpty(json)) {
                    finishReadingLayer(messageCell, currentMessageObject, stickerSet, path.isFile() ? null : document, false);
                    return;
                }
                RLottieNative animation = RLottieNative.createFromRawJson(json, metaData);
                if (animation == null || metaData[0] <= 0) {
                    if (animation != null) {
                        animation.recycle();
                    }
                    finishReadingLayer(messageCell, currentMessageObject, stickerSet, null, false);
                    return;
                }
                lottieNatives[a] = animation;
                frameCounts[a] = metaData[0];
            }
            AndroidUtilities.runOnUIThread(() -> {
                loadingInBackground = false;
                if (!secondLoadingInBackground && destroyAfterLoading) {
                    recycle(true);
                    return;
                }
                nativePtr = lottieNatives[0];
                checkChoreographer();
                if (messageCell.getMessageObject() == currentMessageObject) {
                    DownloadController.getInstance(account).removeLoadingFileObserver(messageCell);
                    messageCell.setCurrentDiceValue(!currentMessageObject.wasUnread);
                }
                scheduleNextGetFrame();
                invalidateInternal();
            });
        });

        return true;
    }

    public boolean setDiceNumber(ChatMessageCell messageCell, int number, TLRPC.TL_messages_stickerSet stickerSet, boolean instant) {
        if (invalidResult || nativePtr == null || number < 1 || number > 64 || stickerSet.documents.size() < 21) {
            return false;
        }
        if (secondNativePtr != null) {
            return true;
        }
        if (secondLoadingInBackground) {
            return false;
        }
        init(number);
        MessageObject currentMessageObject = messageCell.getMessageObject();
        int account = messageCell.getMessageObject().currentAccount;

        secondLoadingInBackground = true;
        Utilities.globalQueue.postRunnable(() -> {
            if (destroyAfterLoading) {
                AndroidUtilities.runOnUIThread(() -> {
                    secondLoadingInBackground = false;
                    if (!loadingInBackground && destroyAfterLoading) {
                        recycle(true);
                    }
                });
                return;
            }

            for (int a = 0; a < secondLottieNatives.length; a++) {
                if (secondLottieNatives[a] != null) {
                    continue;
                }
                int num;
                if (a == 0) {
                    if (left == ReelValue.bar) {
                        num = 5;
                    } else if (left == ReelValue.berries) {
                        num = 6;
                    } else if (left == ReelValue.lemon) {
                        num = 7;
                    } else if (left == ReelValue.seven) {
                        num = 4;
                    } else {
                        num = 3;
                    }
                } else if (a == 1) {
                    if (center == ReelValue.bar) {
                        num = 11;
                    } else if (center == ReelValue.berries) {
                        num = 12;
                    } else if (center == ReelValue.lemon) {
                        num = 13;
                    } else if (center == ReelValue.seven) {
                        num = 10;
                    } else {
                        num = 9;
                    }
                } else {
                    if (right == ReelValue.bar) {
                        num = 17;
                    } else if (right == ReelValue.berries) {
                        num = 18;
                    } else if (right == ReelValue.lemon) {
                        num = 19;
                    } else if (right == ReelValue.seven) {
                        num = 16;
                    } else {
                        num = 15;
                    }
                }
                TLRPC.Document document = stickerSet.documents.get(num);
                File path = FileLoader.getInstance(account).getPathToAttach(document, true);
                String json = AndroidUtilities.readRes(path, 0);
                if (TextUtils.isEmpty(json)) {
                    finishReadingLayer(messageCell, currentMessageObject, stickerSet, path.isFile() ? null : document, true);
                    return;
                }
                RLottieNative animation = RLottieNative.createFromRawJson(json);
                if (animation == null || animation.getFrameCount() <= 0) {
                    if (animation != null) {
                        animation.recycle();
                    }
                    finishReadingLayer(messageCell, currentMessageObject, stickerSet, null, true);
                    return;
                }
                secondLottieNatives[a] = animation;
                secondFrameCounts[a] = animation.getFrameCount();
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (instant && bothRenderingBitmapsAreNull() && loadFrameTask == null) {
                    isDice = 2;
                    setLastFrame = true;
                }
                secondLoadingInBackground = false;
                if (!loadingInBackground && destroyAfterLoading) {
                    recycle(true);
                    return;
                }
                secondNativePtr = secondLottieNatives[0];
                if (messageCell.getMessageObject() == currentMessageObject) {
                    DownloadController.getInstance(account).removeLoadingFileObserver(messageCell);
                    messageCell.setCurrentDiceValue(instant);
                }
                scheduleNextGetFrame();
                invalidateInternal();
            });
        });
        // The unread result is consumed only once all layers have been loaded.
        return false;
    }

    @Override
    public void recycle(boolean uiThread) {
        isRunning = false;
        isRecycled = true;
        checkRunningTasks();
        checkChoreographer();
        if (loadingInBackground || secondLoadingInBackground) {
            destroyAfterLoading = true;
        } else if (loadFrameTask == null) {
            recycleInternal(true);
            recycleResources();
        } else {
            destroyWhenDone = true;
        }
    }

    @Override
    protected void decodeFrameFinishedInternal() {
        if (destroyWhenDone) {
            checkRunningTasks();
            if (loadFrameTask == null) {
                recycleInternal(false);
            }
        }
        if (nativePtr == null && secondNativePtr == null) {
            recycleResources();
            return;
        }
        waitingForNextTask = true;
        if (!hasParentView()) {
            stop();
        }
        scheduleNextGetFrame();
    }

    private void recycleInternal(boolean resetParent) {
        for (int a = 0; a < lottieNatives.length; a++) {
            if (lottieNatives[a] != null) {
                if (resetParent && lottieNatives[a] == nativePtr) {
                    nativePtr = null;
                }
                lottieNatives[a].recycle();
                lottieNatives[a] = null;
            }
        }
        for (int a = 0; a < secondLottieNatives.length; a++) {
            if (secondLottieNatives[a] != null) {
                if (resetParent && secondLottieNatives[a] == secondNativePtr) {
                    secondNativePtr = null;
                }
                secondLottieNatives[a].recycle();
                secondLottieNatives[a] = null;
            }
        }
    }
}
