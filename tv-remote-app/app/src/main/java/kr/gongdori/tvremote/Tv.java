package kr.gongdori.tvremote;

/** LG TV, 삼성 TV 공통 */
interface Tv {
    boolean isOpen();

    /** TV가 준 허락 열쇠 (다음부터 묻지 않게) */
    String key();

    /** 유선, 무선 MAC 주소 (TV 켜기에 써요) */
    String[] macs();

    void toast(String message);

    void close();
}
