package com.cashroute.adapter;

import java.util.List;

import com.cashroute.dto.AiParsedTransaction;

public interface AiAdapter {
    List<AiParsedTransaction> parseTransactions(String text, List<byte[]> images);
}
