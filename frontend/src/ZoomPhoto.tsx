import { useLayoutEffect, useRef, useState, type MouseEvent } from "react";
import { API_URL, type Item } from "./backend";
import { Icon } from "./icons";
import { Photo } from "./ui";

/** 누르면 화면 가득 볼 수 있는 물품 사진. 사진이 없는 물품은 아이콘만 보여 줍니다. */
export function ZoomPhoto({ item, iconSize }: { item: Item; iconSize: number }) {
  const viewer = useRef<HTMLDialogElement>(null);
  /** false 면 화면에 맞춘 전체 사진, true 면 원래 크기 */
  const [full, setFull] = useState(false);

  // 원래 크기가 화면보다 크면 가운데부터 보여 줍니다.
  useLayoutEffect(() => {
    const box = viewer.current;
    if (full && box) box.scrollTo((box.scrollWidth - box.clientWidth) / 2, (box.scrollHeight - box.clientHeight) / 2);
  }, [full]);

  if (!item.imageUrl) return <Photo item={item} iconSize={iconSize} />;

  function tapPhoto(e: MouseEvent<HTMLImageElement>) {
    const shrunk = e.currentTarget.naturalWidth > e.currentTarget.clientWidth;
    if (!full && !shrunk) return; // 이미 원래 크기면 바깥을 누른 것처럼 닫습니다.
    e.stopPropagation();
    setFull(!full);
  }

  return (
    <>
      <button
        type="button"
        className="zoom-photo"
        aria-label="사진 크게 보기"
        onClick={() => viewer.current?.showModal()}
      >
        <Photo item={item} iconSize={iconSize} />
        <span className="zoom-photo__hint">
          <Icon name="search" size={18} />
        </span>
      </button>
      <dialog
        ref={viewer}
        className="viewer"
        aria-label={`${item.name} 사진`}
        onClick={() => viewer.current?.close()}
        onClose={() => setFull(false)}
      >
        <button type="button" className="viewer__close" aria-label="닫기">
          <Icon name="close" />
        </button>
        <img className={full ? "is-full" : ""} src={API_URL + item.imageUrl} alt={item.name} onClick={tapPhoto} />
      </dialog>
    </>
  );
}
