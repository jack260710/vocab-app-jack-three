import React from 'react';
import { View, Text, StyleSheet } from 'react-native';

export function ReviewScreen() {
  return (
    <View style={styles.container}>
      <Text style={styles.title}>SM-2 复习</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: {
    fontSize: 20,
  },
});
