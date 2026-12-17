/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.ListView;

/**
 * 支持"列表项左右滑动"的 ListView（D 的快捷手势功能入口）。
 * <p>
 * 判定为一次滑动的条件（三条同时满足）：
 * <ol>
 * <li>水平位移超过 48dp —— 避免轻点和手指抖动被误判；</li>
 * <li>水平位移大于垂直位移的 1.5 倍 —— 避免和上下滚动抢事件；</li>
 * <li>手指抬起时才上报方向，按下到抬起之间不做任何业务操作。</li>
 * </ol>
 * 未判定为滑动时，事件照旧交给 {@link ListView}，因此点击、长按多选、
 * 上下滚动等原有行为都不受影响。
 * <p>
 * 一旦判定进入滑动，会先向父类补发一个 ACTION_CANCEL，
 * 放弃 ListView 自己已经开始的按压/滚动状态，再把后续事件全部消费掉。
 */
public class SwipeListView extends ListView {

    /**
     * 列表项滑动回调。
     * position 与 OnItemClickListener 的位置一致（已含 header 偏移），
     * 使用方需要自行减去 header 数量再换算成 adapter 位置。
     */
    public interface OnItemSwipeListener {
        /**
         * @param position 列表位置
         * @param toLeft   true 向左滑，false 向右滑
         */
        void onItemSwiped(int position, boolean toLeft);
    }

    private OnItemSwipeListener mSwipeListener;

    /** 判定滑动所需的最小水平位移（像素），按屏幕密度换算成 48dp */
    private int mMinSwipeDistance;

    /** 按下时的横坐标，用来判断方向 */
    private float mDownX;

    private float mDownY;

    /** 按下时命中的列表位置，INVALID_POSITION 表示没有命中任何一项 */
    private int mTouchPosition = INVALID_POSITION;

    /** 本次手势是否已经判定为滑动 */
    private boolean mSwiping;

    public SwipeListView(Context context) {
        this(context, null);
    }

    public SwipeListView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SwipeListView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mMinSwipeDistance = (int) (context.getResources().getDisplayMetrics().density * 48);
    }

    public void performItemAction(android.view.View row, boolean delete) {
        int position = getPositionForView(row);
        if (position != INVALID_POSITION && mSwipeListener != null) {
            mSwipeListener.onItemSwiped(position, delete);
        }
    }

    public void setOnItemSwipeListener(OnItemSwipeListener listener) {
        mSwipeListener = listener;
    }

    /**
     * 手势状态机：DOWN 记录起点和命中项；MOVE 判定是否进入滑动；
     * UP 上报方向；CANCEL 复位。未进入滑动的事件一律交给父类。
     */
    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = ev.getX();
                mDownY = ev.getY();
                mSwiping = false;
                mTouchPosition = pointToPosition((int) ev.getX(), (int) ev.getY());
                break;
            case MotionEvent.ACTION_MOVE:
                if (mSwiping) {
                    // 已经进入滑动，后续移动事件全部消费，避免列表跟着滚动
                    return true;
                }
                if (mTouchPosition == INVALID_POSITION) {
                    break;
                }
                float dx = ev.getX() - mDownX;
                float dy = ev.getY() - mDownY;
                if (Math.abs(dx) > mMinSwipeDistance && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    mSwiping = true;
                    // 先给 ListView 补一个取消事件，放弃它已经开始的按压/滚动状态
                    MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.onTouchEvent(cancel);
                    cancel.recycle();
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (mSwiping) {
                    boolean toLeft = ev.getX() < mDownX;
                    if (mSwipeListener != null && mTouchPosition != INVALID_POSITION) {
                        mSwipeListener.onItemSwiped(mTouchPosition, toLeft);
                    }
                    mSwiping = false;
                    mTouchPosition = INVALID_POSITION;
                    return true;
                }
                mTouchPosition = INVALID_POSITION;
                break;
            case MotionEvent.ACTION_CANCEL:
                mSwiping = false;
                mTouchPosition = INVALID_POSITION;
                break;
            default:
                break;
        }
        boolean handled = super.onTouchEvent(ev);
        if (!handled && ev.getAction() == MotionEvent.ACTION_UP) return performClick();
        return handled;
    }
}